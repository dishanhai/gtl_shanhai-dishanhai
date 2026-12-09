use flate2::{Compression, write::DeflateEncoder};
use serde::{
    Deserialize, Deserializer,
    de::{self, MapAccess, Visitor},
};
use serde_json::{Map, Value, value::RawValue};
use sha2::{Digest, Sha256};
#[cfg(any(feature = "jni", test))]
mod chaos_sky;
#[cfg(any(feature = "jni", test))]
mod guide_geometry;
#[cfg(any(feature = "jni", test))]
mod guide_graph;
use std::{
    borrow::Cow,
    collections::{BTreeSet, HashMap},
    fmt,
    io::{self, Write},
};

pub const VERSION: u8 = 1;
pub const ABI: u8 = 1;
pub const MAX_SOURCE: usize = 64 * 1024 * 1024;
const MAX_AXIS: usize = 65536;
const MAX_ROWS: usize = 1 << 20;
const MAX_METADATA: usize = 1024 * 1024;
const RAW: u8 = 0;
const PACKED: u8 = 1;
const RLE: u8 = 2;
const SPARSE: u8 = 3;
const BITMAP: u8 = 4;
const REGION_WIDTH: usize = 4;
const MAX_REGIONS: usize = 32768;

#[derive(Clone, Copy)]
pub enum Compress {
    None,
    Auto,
    Deflate,
}

#[derive(Deserialize)]
struct Row<'a>(#[serde(borrow)] Cow<'a, str>);

struct Document<'a> {
    grid: &'a RawValue,
    metadata: Map<String, Value>,
}

impl<'de> Deserialize<'de> for Document<'de> {
    fn deserialize<D: Deserializer<'de>>(deserializer: D) -> Result<Self, D::Error> {
        struct Fields;
        impl<'de> Visitor<'de> for Fields {
            type Value = Document<'de>;

            fn expecting(&self, fmt: &mut fmt::Formatter) -> fmt::Result {
                fmt.write_str("a structure object with an aisles grid")
            }

            fn visit_map<A: MapAccess<'de>>(self, mut input: A) -> Result<Self::Value, A::Error> {
                let mut metadata = Map::new();
                let mut grid = None;
                let mut metadata_bytes = 0;
                while let Some(key) = input.next_key::<String>()? {
                    if key == "aisles" {
                        if grid.is_some() {
                            return Err(de::Error::duplicate_field("aisles"));
                        }
                        grid = Some(input.next_value()?);
                    } else {
                        if metadata.contains_key(&key) {
                            return Err(de::Error::custom(format!("duplicate field {key}")));
                        }
                        let raw = input.next_value::<&RawValue>()?;
                        metadata_bytes += key.len() + raw.get().len();
                        if metadata_bytes > MAX_METADATA {
                            return Err(de::Error::custom("metadata byte budget"));
                        }
                        let value = serde_json::from_str(raw.get()).map_err(de::Error::custom)?;
                        metadata.insert(key, value);
                    }
                }
                Ok(Document {
                    grid: grid.ok_or_else(|| de::Error::missing_field("aisles"))?,
                    metadata,
                })
            }
        }
        deserializer.deserialize_map(Fields)
    }
}

pub fn fingerprint(source: &[u8]) -> [u8; 32] {
    Sha256::digest(source).into()
}

pub fn compile(source: &[u8], compression: Compress) -> io::Result<Vec<u8>> {
    if source.len() > MAX_SOURCE {
        return Err(invalid("JSON byte budget exceeded"));
    }
    let Document { grid, metadata } = serde_json::from_slice(source)?;
    if integer(metadata.get("format_version")) != Some(1) {
        return Err(invalid("unsupported format_version"));
    }
    let size = metadata
        .get("size")
        .and_then(Value::as_array)
        .filter(|axes| axes.len() == 3)
        .ok_or_else(|| invalid("expected size [x,y,z]"))?;
    let [width, height, depth] = [axis(&size[0])?, axis(&size[1])?, axis(&size[2])?];
    if height * depth > MAX_ROWS || width as u64 * height as u64 * depth as u64 > MAX_SOURCE as u64
    {
        return Err(invalid("grid budget exceeded"));
    }
    let metadata = serde_json::to_vec(&metadata)?;
    if metadata.len() > MAX_METADATA {
        return Err(invalid("metadata byte budget exceeded"));
    }
    let mut compiler = Grid::new(width, height, depth);
    let mut deserializer = serde_json::Deserializer::from_str(grid.get());
    deserializer.deserialize_seq(&mut compiler)?;
    let mut grid = section(2, compiler.encode(), compression)?;
    if !matches!(compression, Compress::Auto)
        && let Some(regions) = compiler.encode_regions()
    {
        let candidate = section(3, regions, compression)?;
        let (old, new) = match compression {
            Compress::None => (
                compressed(&grid.data, Compression::default())?.len(),
                compressed(&candidate.data, Compression::default())?.len(),
            ),
            _ => (grid.data.len(), candidate.data.len()),
        };
        if new + 64 < old - old / 50 {
            grid = candidate;
        }
    }
    let sections = [section(1, metadata, compression)?, grid];
    let mut output = Vec::with_capacity(64 + sections.iter().map(|s| s.data.len()).sum::<usize>());
    output.extend(b"GTBS");
    output.extend([VERSION, ABI, 0]);
    output.extend(fingerprint(source));
    varint(&mut output, sections.len() as u32);
    for section in &sections {
        output.extend([section.kind, section.codec]);
        varint(&mut output, section.plain);
        varint(&mut output, section.data.len() as u32);
    }
    for section in sections {
        output.extend(section.data);
    }
    output.extend(crc32fast::hash(&output).to_le_bytes());
    Ok(output)
}

pub fn inspect(binary: &[u8]) -> io::Result<[u8; 32]> {
    if binary.len() < 44
        || binary.len() > 2 * MAX_SOURCE + 2048
        || binary[..7] != [b'G', b'T', b'B', b'S', VERSION, ABI, 0]
    {
        return Err(invalid("invalid GTBSS header"));
    }
    let crc = binary.len() - 4;
    if crc32fast::hash(&binary[..crc]).to_le_bytes() != binary[crc..] {
        return Err(invalid("GTBSS checksum mismatch"));
    }
    Ok(binary[7..39].try_into().expect("header length checked"))
}

fn integer(value: Option<&Value>) -> Option<usize> {
    let text = value?.as_number()?.to_string();
    let (mantissa, power) = match text.split_once(['e', 'E']) {
        Some((mantissa, exponent)) => (mantissa, exponent.parse::<i32>().ok()?),
        None => (text.as_str(), 0),
    };
    let (whole, fraction) = mantissa.split_once('.').unwrap_or((mantissa, ""));
    if whole.starts_with('-') {
        return None;
    }
    let digits = format!("{whole}{fraction}");
    let digits = digits.trim_start_matches('0');
    if digits.is_empty() {
        return Some(0);
    }
    let significant = digits.trim_end_matches('0');
    let power = power
        .checked_sub(fraction.len().try_into().ok()?)?
        .checked_add((digits.len() - significant.len()).try_into().ok()?)?;
    if !(0..=5).contains(&power) {
        return None;
    }
    significant
        .parse::<usize>()
        .ok()?
        .checked_mul(10usize.pow(power as u32))
}

fn axis(value: &Value) -> io::Result<usize> {
    integer(Some(value))
        .filter(|axis| (1..=MAX_AXIS).contains(axis))
        .ok_or_else(|| invalid("axis out of range"))
}

fn invalid(message: impl Into<String>) -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, message.into())
}

struct Grid<'a> {
    width: usize,
    height: usize,
    depth: usize,
    rows: Vec<Cow<'a, str>>,
    row_ids: HashMap<Cow<'a, str>, u32>,
    layers: Vec<Vec<u32>>,
    layer_ids: HashMap<Vec<u32>, u32>,
    layer_refs: Vec<u32>,
    palette: BTreeSet<u16>,
}

impl<'a> Grid<'a> {
    fn new(width: usize, height: usize, depth: usize) -> Self {
        Self {
            width,
            height,
            depth,
            rows: Vec::new(),
            row_ids: HashMap::new(),
            layers: Vec::new(),
            layer_ids: HashMap::new(),
            layer_refs: Vec::with_capacity(depth),
            palette: BTreeSet::new(),
        }
    }

    fn write_header(&self, output: &mut Vec<u8>) -> Vec<u32> {
        for value in [self.width, self.height, self.depth, self.palette.len()] {
            varint(output, value as u32);
        }
        let mut symbols = vec![0; 65536];
        for (i, symbol) in self.palette.iter().enumerate() {
            symbols[*symbol as usize] = i as u32;
            output.extend(symbol.to_le_bytes());
        }
        symbols
    }

    fn encode(&self) -> Vec<u8> {
        let mut output = Vec::new();
        let symbols = self.write_header(&mut output);
        let palette_size = self.palette.len();
        let bits = width_for(palette_size);
        varint(&mut output, self.rows.len() as u32);
        let mut values = Vec::with_capacity(self.width);
        let mut frequencies = vec![0u32; palette_size];
        let mut runs = Vec::new();
        let mut sparse = Vec::new();
        let mut packed = Vec::new();
        for row in &self.rows {
            values.clear();
            values.extend(row.encode_utf16().map(|c| symbols[c as usize]));
            for &value in &values {
                frequencies[value as usize] += 1;
            }
            let mut default = values[0];
            for &index in &values {
                if frequencies[index as usize] > frequencies[default as usize] {
                    default = index;
                }
            }
            packed.clear();
            packed.push(match bits {
                8 => RAW,
                1 if palette_size == 2 => BITMAP,
                _ => PACKED,
            });
            bitpack(&mut packed, &values, bits);
            run_length(&mut runs, &values);
            let mut best = smaller(&packed, &runs);
            let changes = values.len() - frequencies[default as usize] as usize;
            if changes < values.len() / 2 {
                sparse.clear();
                sparse.push(SPARSE);
                varint(&mut sparse, default);
                varint(&mut sparse, changes as u32);
                let mut previous = 0;
                for (i, &value) in values.iter().enumerate() {
                    if value != default {
                        varint(&mut sparse, (i + 1 - previous) as u32);
                        varint(&mut sparse, value);
                        previous = i + 1;
                    }
                }
                best = smaller(best, &sparse);
            }
            output.extend(best);
            for &value in &values {
                frequencies[value as usize] = 0;
            }
        }
        self.write_layers(&mut output, &mut packed, &mut runs);
        output
    }

    fn encode_regions(&self) -> Option<Vec<u8>> {
        let tiles_per_row = self.width.div_ceil(REGION_WIDTH);
        let tiles = self.rows.len() * tiles_per_row;
        if self.width < 32 || !(512..=MAX_SOURCE / 32).contains(&tiles) {
            return None;
        }
        let default = *self.palette.first()?;
        let mut region_ids = HashMap::new();
        let mut regions = Vec::new();
        let mut refs = Vec::with_capacity(tiles);
        for row in &self.rows {
            let mut symbols = row.encode_utf16();
            for _ in 0..tiles_per_row {
                let region: [u16; REGION_WIDTH] =
                    std::array::from_fn(|_| symbols.next().unwrap_or(default));
                let next = regions.len() as u32;
                let id = *region_ids.entry(region).or_insert(next);
                if id == next {
                    if regions.len() == MAX_REGIONS {
                        return None;
                    }
                    regions.push(region);
                }
                refs.push(id);
            }
        }
        let mut output = Vec::new();
        let symbols = self.write_header(&mut output);
        let bits = width_for(self.palette.len());
        varint(&mut output, REGION_WIDTH as u32);
        varint(&mut output, regions.len() as u32);
        for region in &regions {
            bitpack(&mut output, &region.map(|c| symbols[c as usize]), bits);
        }
        varint(&mut output, self.rows.len() as u32);
        let mut packed = Vec::new();
        let mut runs = Vec::new();
        for row in refs.chunks_exact(tiles_per_row) {
            references(&mut output, row, regions.len(), &mut packed, &mut runs);
        }
        self.write_layers(&mut output, &mut packed, &mut runs);
        Some(output)
    }

    fn write_layers(&self, output: &mut Vec<u8>, packed: &mut Vec<u8>, runs: &mut Vec<u8>) {
        varint(output, self.layers.len() as u32);
        for layer in &self.layers {
            references(output, layer, self.rows.len(), packed, runs);
        }
        references(output, &self.layer_refs, self.layers.len(), packed, runs);
    }
}

impl<'de> Visitor<'de> for &mut Grid<'de> {
    type Value = ();

    fn expecting(&self, fmt: &mut fmt::Formatter) -> fmt::Result {
        fmt.write_str("an array of rectangular aisles")
    }

    fn visit_seq<A: de::SeqAccess<'de>>(self, mut aisles: A) -> Result<(), A::Error> {
        while let Some(layer) = aisles.next_element_seed(Layer(self))? {
            if self.layer_refs.len() == self.depth {
                return Err(de::Error::custom("too many aisles"));
            }
            let next = self.layers.len() as u32;
            let id = *self.layer_ids.entry(layer.clone()).or_insert(next);
            if id == next {
                self.layers.push(layer);
            }
            self.layer_refs.push(id);
        }
        if self.layer_refs.len() != self.depth {
            return Err(de::Error::custom("incorrect aisle count"));
        }
        Ok(())
    }
}

struct Layer<'a, 'de>(&'a mut Grid<'de>);

impl<'de> de::DeserializeSeed<'de> for Layer<'_, 'de> {
    type Value = Vec<u32>;

    fn deserialize<D: Deserializer<'de>>(self, deserializer: D) -> Result<Self::Value, D::Error> {
        deserializer.deserialize_seq(self)
    }
}

impl<'de> Visitor<'de> for Layer<'_, 'de> {
    type Value = Vec<u32>;

    fn expecting(&self, fmt: &mut fmt::Formatter) -> fmt::Result {
        fmt.write_str("an array of row strings")
    }

    fn visit_seq<A: de::SeqAccess<'de>>(self, mut rows: A) -> Result<Self::Value, A::Error> {
        let grid = self.0;
        let z = grid.layer_refs.len();
        let mut layer = Vec::with_capacity(grid.height);
        while let Some(Row(row)) = rows.next_element()? {
            let y = layer.len();
            if y == grid.height || z == grid.depth {
                return Err(de::Error::custom(format!(
                    "unexpected row at aisles[{z}][{y}]"
                )));
            }
            let id = if let Some(id) = grid.row_ids.get(row.as_ref()) {
                *id
            } else {
                if row.encode_utf16().count() != grid.width {
                    return Err(de::Error::custom(format!(
                        "wrong width at aisles[{z}][{y}]"
                    )));
                }
                grid.palette.extend(row.encode_utf16());
                let id = grid.rows.len() as u32;
                grid.row_ids.insert(row.clone(), id);
                grid.rows.push(row);
                id
            };
            layer.push(id);
        }
        if layer.len() != grid.height {
            return Err(de::Error::custom(format!("wrong height at aisles[{z}]")));
        }
        Ok(layer)
    }
}

struct Section {
    kind: u8,
    codec: u8,
    plain: u32,
    data: Vec<u8>,
}

fn section(kind: u8, data: Vec<u8>, mode: Compress) -> io::Result<Section> {
    if data.len() > MAX_SOURCE {
        return Err(invalid("section byte budget exceeded"));
    }
    let mut section = Section {
        kind,
        codec: 0,
        plain: data.len() as u32,
        data,
    };
    let level = match mode {
        Compress::None => return Ok(section),
        Compress::Auto => Compression::fast(),
        Compress::Deflate => Compression::best(),
    };
    let compressed = compressed(&section.data, level)?;
    if matches!(mode, Compress::Deflate) || compressed.len() + 32 < section.data.len() {
        section.codec = 1;
        section.data = compressed;
    }
    Ok(section)
}

fn compressed(data: &[u8], level: Compression) -> io::Result<Vec<u8>> {
    let mut encoder = DeflateEncoder::new(Vec::new(), level);
    encoder.write_all(data)?;
    encoder.finish()
}

fn varint(out: &mut Vec<u8>, mut value: u32) {
    while value > 127 {
        out.push((value as u8) | 128);
        value >>= 7;
    }
    out.push(value as u8);
}

fn width_for(count: usize) -> u32 {
    usize::BITS - (count - 1).leading_zeros()
}

fn bitpack(out: &mut Vec<u8>, values: &[u32], bits: u32) {
    if bits == 0 {
        return;
    }
    let (mut pending, mut used) = (0, 0);
    for &value in values {
        pending |= value << used;
        used += bits;
        while used >= 8 {
            out.push(pending as u8);
            pending >>= 8;
            used -= 8;
        }
    }
    if used != 0 {
        out.push(pending as u8);
    }
}

fn run_length(out: &mut Vec<u8>, values: &[u32]) {
    out.clear();
    out.push(RLE);
    let mut i = 0;
    while i < values.len() {
        let start = i;
        let value = values[i];
        i += 1;
        while i < values.len() && values[i] == value {
            i += 1;
        }
        varint(out, (i - start) as u32);
        varint(out, value);
    }
}

fn smaller<'a>(first: &'a [u8], second: &'a [u8]) -> &'a [u8] {
    if second.len() < first.len() {
        second
    } else {
        first
    }
}

fn references(
    out: &mut Vec<u8>,
    values: &[u32],
    count: usize,
    packed: &mut Vec<u8>,
    runs: &mut Vec<u8>,
) {
    packed.clear();
    packed.push(PACKED);
    bitpack(packed, values, width_for(count));
    run_length(runs, values);
    out.extend(smaller(packed, runs));
}

#[cfg(feature = "jni")]
mod jvm;
#[cfg(feature = "jni")]
mod recipe_archive;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn deterministic_with_escaped_rows_and_metadata() {
        let source = br#"{"size":[5,1,2],"aisles":[["A.A~~"],["A.A~~"]],"format_version":1,"extra":{"n":1234567890000000000000}}"#;
        let output = compile(source, Compress::Auto).unwrap();
        assert_eq!(inspect(&output).unwrap(), fingerprint(source));
        assert_eq!(output, compile(source, Compress::Auto).unwrap());
        assert_ne!(output, compile(source, Compress::Deflate).unwrap());
    }

    #[test]
    fn diagnostic_locates_bad_row_and_bounds_dimensions() {
        let source = br#"{"size":[3,1,1],"aisles":[["AA"]],"format_version":1}"#;
        assert!(
            compile(source, Compress::Auto)
                .unwrap_err()
                .to_string()
                .contains("aisles[0][0]")
        );
        let source = br#"{"size":[65536,65536,65536],"aisles":[],"format_version":1}"#;
        assert!(
            compile(source, Compress::Auto)
                .unwrap_err()
                .to_string()
                .contains("grid budget")
        );
    }

    #[test]
    fn region_candidate_uses_complete_chunk_contents() {
        let mut grid = Grid::new(32, 1, 1);
        grid.rows = (0..128)
            .map(|i| {
                let suffix = if i % 2 == 0 { "A .~" } else { "A.~ " };
                Cow::Owned(format!("{i:04}{}", suffix.repeat(7)))
            })
            .collect();
        grid.palette
            .extend(grid.rows.iter().flat_map(|row| row.encode_utf16()));
        grid.layers.push(vec![0]);
        grid.layer_refs.push(0);
        let encoded = grid.encode_regions().unwrap();
        let palette_size = grid.palette.len();
        assert_eq!(&encoded[..4], &[32, 1, 1, palette_size as u8]);
        assert_eq!(encoded[4 + palette_size * 2], REGION_WIDTH as u8);
        // Each of the 128 leading chunks is distinct, and each suffix contributes another entry.
        assert_eq!(
            &encoded[5 + palette_size * 2..7 + palette_size * 2],
            &[130, 1]
        );
    }
}
