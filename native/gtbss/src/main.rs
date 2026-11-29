use gtbss_native::{Compress, MAX_SOURCE, compile, fingerprint, inspect};
use std::{
    env, fs,
    io::{self, Read, Write},
    path::{Path, PathBuf},
    sync::atomic::{AtomicUsize, Ordering},
    thread,
    time::Instant,
};

const EXTENSION: &str = ".gtstructure.bin";

fn main() -> std::process::ExitCode {
    match run() {
        Ok(()) => std::process::ExitCode::SUCCESS,
        Err(error) => {
            eprintln!("gtbss: {error}");
            std::process::ExitCode::FAILURE
        }
    }
}

fn run() -> io::Result<()> {
    let args: Vec<_> = env::args_os().skip(1).collect();
    match args
        .first()
        .and_then(|name| name.to_str())
        .unwrap_or_default()
    {
        "compile" if args.len() == 3 => {
            compile_file(Path::new(&args[1]), Path::new(&args[2]), Compress::Auto)
        }
        "compile-all" if args.len() == 3 || args.len() == 4 => {
            let inputs = discover(Path::new(&args[1]))?;
            let workers = match args.get(3) {
                Some(value) => value
                    .to_str()
                    .and_then(|value| value.parse::<usize>().ok())
                    .filter(|value| (1..=32).contains(value))
                    .ok_or_else(|| invalid("worker count must be 1 through 32"))?,
                None => thread::available_parallelism()
                    .map(usize::from)
                    .unwrap_or(1)
                    .min(4),
            };
            batch(Path::new(&args[1]), Path::new(&args[2]), &inputs, workers)
        }
        "verify" if args.len() == 3 => {
            let binary = read(Path::new(&args[2]), MAX_SOURCE * 2 + 2048)?;
            if inspect(&binary)? != fingerprint(&read(Path::new(&args[1]), MAX_SOURCE)?) {
                return Err(invalid("source fingerprint mismatch"));
            }
            println!("GTBSS header, fingerprint and checksum verified");
            Ok(())
        }
        "inspect" if args.len() == 2 => {
            let binary = read(Path::new(&args[1]), MAX_SOURCE * 2 + 2048)?;
            let hash = inspect(&binary)?;
            let hex: String = hash.iter().map(|b| format!("{b:02x}")).collect();
            println!(
                "GTBSS v{} ABI {} size={} sha256={hex}",
                binary[4],
                binary[5],
                binary.len()
            );
            Ok(())
        }
        "analyze" | "benchmark" if args.len() == 2 => {
            let root = Path::new(&args[1]);
            for path in discover(root)? {
                let source = read(&path, MAX_SOURCE)?;
                let bench = args[0] == "benchmark";
                if bench {
                    for _ in 0..3 {
                        std::hint::black_box(compile(&source, Compress::Auto)?);
                    }
                }
                let start = Instant::now();
                let iterations = if bench { 10 } else { 1 };
                let mut bytes = 0;
                for _ in 0..iterations {
                    bytes = std::hint::black_box(compile(&source, Compress::Auto)?).len();
                }
                println!(
                    "{} json={} bin={bytes} rust_ms={:.3}",
                    path.display(),
                    source.len(),
                    start.elapsed().as_secs_f64() * 1000.0 / iterations as f64
                );
            }
            Ok(())
        }
        _ => Err(invalid(
            "usage: gtbss compile JSON BIN | compile-all RESOURCES OUTPUT [WORKERS] | verify JSON BIN | inspect BIN | analyze RESOURCES | benchmark RESOURCES",
        )),
    }
}

fn discover(root: &Path) -> io::Result<Vec<PathBuf>> {
    let assets = root.join("assets");
    let mut paths = Vec::new();
    for item in fs::read_dir(assets)? {
        let path = item?.path().join("multiblock");
        if path.is_dir() {
            walk(&path, &mut paths)?;
        }
    }
    paths.sort();
    Ok(paths)
}

fn walk(root: &Path, paths: &mut Vec<PathBuf>) -> io::Result<()> {
    for item in fs::read_dir(root)? {
        let item = item?;
        let path = item.path();
        let kind = item.file_type()?;
        if kind.is_dir() {
            walk(&path, paths)?;
        } else if kind.is_file() && path.extension().is_some_and(|ext| ext == "json") {
            paths.push(path);
        }
    }
    Ok(())
}

fn batch(root: &Path, output: &Path, inputs: &[PathBuf], workers: usize) -> io::Result<()> {
    let start = Instant::now();
    let largest = inputs.iter().try_fold(0, |largest, path| {
        fs::metadata(path).map(|info| largest.max(info.len()))
    })?;
    if largest > MAX_SOURCE as u64 {
        return Err(invalid("batch input exceeds JSON byte budget"));
    }
    // Estimate transient storage from the largest input and cap the entire worker group.
    const BATCH_BUDGET: u64 = 512 * 1024 * 1024;
    let estimated_per_worker = largest * 6 + 16 * 1024 * 1024;
    let workers = workers
        .min((BATCH_BUDGET / estimated_per_worker).max(1) as usize)
        .min(inputs.len());
    let next = AtomicUsize::new(0);
    let changed = AtomicUsize::new(0);
    thread::scope(|scope| -> io::Result<()> {
        let mut tasks = Vec::new();
        for _ in 0..workers {
            tasks.push(scope.spawn(|| -> io::Result<()> {
                while let Some(source) = inputs.get(next.fetch_add(1, Ordering::Relaxed)) {
                    let relative = source.strip_prefix(root).map_err(io::Error::other)?;
                    let target = output.join(relative).with_extension(&EXTENSION[1..]);
                    let json = read(source, MAX_SOURCE)?;
                    if read(&target, 2 * MAX_SOURCE + 2048)
                        .ok()
                        .and_then(|bin| inspect(&bin).ok())
                        .is_some_and(|previous| previous == fingerprint(&json))
                    {
                        continue;
                    }
                    let binary = compile_at(source, &json, Compress::None)?;
                    write(&target, &binary)?;
                    changed.fetch_add(1, Ordering::Relaxed);
                }
                Ok(())
            }));
        }
        for task in tasks {
            task.join()
                .map_err(|_| io::Error::other("GTBSS worker panicked"))??;
        }
        Ok(())
    })?;
    println!(
        "GTBSS Rust structures={} compiled={} workers={} elapsed_ms={:.3}",
        inputs.len(),
        changed.load(Ordering::Relaxed),
        workers,
        start.elapsed().as_secs_f64() * 1000.0
    );
    Ok(())
}

fn compile_file(source: &Path, output: &Path, compression: Compress) -> io::Result<()> {
    let binary = compile_at(source, &read(source, MAX_SOURCE)?, compression)?;
    write(output, &binary)
}

fn compile_at(source: &Path, json: &[u8], compression: Compress) -> io::Result<Vec<u8>> {
    compile(json, compression).map_err(|error| invalid(format!("{}: {error}", source.display())))
}

fn read(path: &Path, max: usize) -> io::Result<Vec<u8>> {
    let mut bytes = Vec::new();
    fs::File::open(path)?
        .take(max as u64 + 1)
        .read_to_end(&mut bytes)?;
    if bytes.len() > max {
        return Err(invalid(format!(
            "{}: file byte budget exceeded",
            path.display()
        )));
    }
    Ok(bytes)
}

fn write(path: &Path, bytes: &[u8]) -> io::Result<()> {
    if let Some(parent) = path
        .parent()
        .filter(|parent| !parent.as_os_str().is_empty())
    {
        fs::create_dir_all(parent)?;
    }
    let temporary = path.with_extension(format!("gtbss-{}.tmp", std::process::id()));
    let mut file = fs::OpenOptions::new()
        .write(true)
        .create_new(true)
        .open(&temporary)?;
    let written = file.write_all(bytes);
    drop(file);
    let result = written.and_then(|()| fs::rename(&temporary, path));
    if result.is_err() {
        let _ = fs::remove_file(temporary);
    }
    result
}

fn invalid(message: impl Into<String>) -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, message.into())
}
