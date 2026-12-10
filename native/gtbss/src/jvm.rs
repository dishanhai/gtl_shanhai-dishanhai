use jni::{
    JNIEnv,
    objects::{JByteArray, JClass, JDoubleArray, JIntArray},
    sys::{jboolean, jbyteArray, jfloatArray, jint, jlong},
};

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_dishanhai_gt_1shanhai_api_structure_GTStructureNative_recipeArchiveChecksumNative(
    env: JNIEnv,
    _class: JClass,
    input: JByteArray,
    end: jint,
) -> jlong {
    let result = catch_unwind(AssertUnwindSafe(|| -> Option<u32> {
        let length = env.get_array_length(&input).ok()?;
        if length < end || length as usize > super::recipe_archive::MAX_ARCHIVE || end < 0 {
            return None;
        }
        let bytes = env.convert_byte_array(input).ok()?;
        super::recipe_archive::checksum(&bytes[..end as usize])
    }));
    result.ok().flatten().map_or(-1, jlong::from)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_dishanhai_gt_1shanhai_api_structure_GTStructureNative_guideEllipsePathsNative(
    mut env: JNIEnv,
    _class: JClass,
    input: JDoubleArray,
    segments: jint,
) -> jfloatArray {
    let result = catch_unwind(AssertUnwindSafe(|| -> Option<_> {
        let length = env.get_array_length(&input).ok()? as usize;
        if !(4..=64).contains(&length) {
            return None;
        }
        let mut profiles = [0.; 64];
        env.get_double_array_region(&input, 0, &mut profiles[..length])
            .ok()?;
        let paths = super::guide_geometry::ellipse_paths(&profiles[..length], segments as usize)?;
        let output = env.new_float_array(paths.len() as jint).ok()?;
        env.set_float_array_region(&output, 0, &paths).ok()?;
        Some(output.into_raw())
    }));
    if let Ok(Some(output)) = result {
        return output;
    }
    if !env.exception_check().unwrap_or(true) {
        let _ = env.throw_new(
            "java/lang/IllegalArgumentException",
            "Invalid guide ellipse geometry",
        );
    }
    ptr::null_mut()
}
use std::{
    panic::{AssertUnwindSafe, catch_unwind},
    ptr,
};

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_dishanhai_gt_1shanhai_api_structure_GTStructureNative_guideGraphLayoutNative(
    mut env: JNIEnv,
    _class: JClass,
    count: jint,
    input: JIntArray,
    radial: jboolean,
) -> jfloatArray {
    let result = catch_unwind(AssertUnwindSafe(|| -> Option<_> {
        let length = env.get_array_length(&input).ok()? as usize;
        if length > 4096 {
            return None;
        }
        let mut edges = vec![0; length];
        env.get_int_array_region(&input, 0, &mut edges).ok()?;
        let points = super::guide_graph::layout(count as usize, &edges, radial != 0)?;
        let output = env.new_float_array(points.len() as jint).ok()?;
        env.set_float_array_region(&output, 0, &points).ok()?;
        Some(output.into_raw())
    }));
    if let Ok(Some(output)) = result {
        return output;
    }
    if !env.exception_check().unwrap_or(true) {
        let _ = env.throw_new("java/lang/IllegalArgumentException", "Invalid guide graph");
    }
    ptr::null_mut()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_dishanhai_gt_1shanhai_api_structure_GTStructureNative_nativeAbi(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    super::ABI.into()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_dishanhai_gt_1shanhai_api_structure_GTStructureNative_compileNative(
    mut env: JNIEnv,
    _class: JClass,
    input: JByteArray,
) -> jbyteArray {
    let result = catch_unwind(AssertUnwindSafe(
        || -> Result<_, Box<dyn std::error::Error>> {
            if env.get_array_length(&input)? as usize > super::MAX_SOURCE {
                return Err(super::invalid("JSON byte budget exceeded").into());
            }
            let bytes = env.convert_byte_array(input)?;
            let output = super::compile(&bytes, super::Compress::Auto)?;
            Ok(env.byte_array_from_slice(&output)?.into_raw())
        },
    ));
    match result {
        Ok(Ok(output)) => output,
        failure => {
            let message = match failure {
                Ok(Err(error)) => error.to_string(),
                _ => "Rust GTBSS compilation panicked".to_owned(),
            };
            if !env.exception_check().unwrap_or(true) {
                let _ = env.throw_new("java/io/IOException", message);
            }
            ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_dishanhai_gt_1shanhai_api_structure_GTStructureNative_chaosSkyPlanNative(
    env: JNIEnv,
    _class: JClass,
    universe: jlong,
    origin: jlong,
    dimension_hash: jlong,
    epoch: jlong,
    first: jlong,
) -> jni::sys::jintArray {
    catch_unwind(AssertUnwindSafe(|| {
        let words=super::chaos_sky::plan(universe as u64,origin as u64,dimension_hash as u64,epoch,first)?;
        let output=env.new_int_array(words.len() as jint).ok()?;
        env.set_int_array_region(&output,0,&words).ok()?;
        Some(output.into_raw())
    })).ok().flatten().unwrap_or(ptr::null_mut())
}
