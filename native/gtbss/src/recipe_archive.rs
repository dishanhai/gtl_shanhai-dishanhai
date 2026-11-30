const HEADER: usize = 24;
const ENTRY: usize = 56;
pub const MAX_ARCHIVE: usize = 16 * 1024 * 1024;

/// Validates the fixed framing and reads the checksum for a whole uncompressed GTRB v1 body.
/// The caller supplies the body without its CRC trailer and keeps ownership of the source bytes.
pub fn checksum(body: &[u8]) -> Option<u32> {
    if !(HEADER..=MAX_ARCHIVE - 4).contains(&body.len()) || &body[0..8] != b"GTRB\0\0\0\x01" {
        return None;
    }
    let word = |offset| u32::from_be_bytes(body[offset..offset + 4].try_into().unwrap()) as usize;
    let directory = word(8);
    let payload = word(12);
    let count = word(16);
    let strings = word(20);
    if count > 32_768
        || !(HEADER..=body.len()).contains(&directory)
        || payload != directory + count * ENTRY
        || payload > body.len()
        || !(1..=131_072).contains(&strings)
    {
        return None;
    }
    let mut next = payload;
    for entry in (directory..payload).step_by(ENTRY) {
        let start = word(entry + 16);
        let len = word(entry + 20);
        if start != next || len == 0 || len > body.len() - start {
            return None;
        }
        next = start + len;
    }
    (next == body.len()).then(|| crc32fast::hash(body))
}
