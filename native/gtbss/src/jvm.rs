use jni::{
    JNIEnv,
    objects::{JByteArray, JClass},
    sys::{jbyteArray, jint},
};
use std::{
    panic::{AssertUnwindSafe, catch_unwind},
    ptr,
};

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
