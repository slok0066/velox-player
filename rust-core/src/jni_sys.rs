//! Minimal, zero-dependency JNI C-ABI bindings verified against NDK r28c jni.h.
//! Uses UTF-16 (`NewString`, `GetStringChars`) so full Unicode (including emojis
//! and international subtitle scripts) crosses the boundary without MUTF-8 issues.

use std::ffi::c_void;

pub type JniEnv = *mut *const *const c_void;
pub type JClass = *mut c_void;
pub type JString = *mut c_void;
pub type JBoolean = u8;
pub type JChar = u16;
pub type JSize = i32;
pub type JInt = i32;
pub type JLong = i64;
pub type JFloat = f32;

const SLOT_NEW_STRING: usize = 163;
const SLOT_GET_STRING_LENGTH: usize = 164;
const SLOT_GET_STRING_CHARS: usize = 165;
const SLOT_RELEASE_STRING_CHARS: usize = 166;

type NewStringFn = unsafe extern "system" fn(JniEnv, *const JChar, JSize) -> JString;
type GetStringLengthFn = unsafe extern "system" fn(JniEnv, JString) -> JSize;
type GetStringCharsFn = unsafe extern "system" fn(JniEnv, JString, *mut JBoolean) -> *const JChar;
type ReleaseStringCharsFn = unsafe extern "system" fn(JniEnv, JString, *const JChar);

/// Reads a Java `String` into an owned Rust `String` using UTF-16.
///
/// # Safety
/// `env` must be a valid `JNIEnv*` for the current thread and `jstr` must be a valid
/// local/global `jstring` reference or null.
pub unsafe fn jstring_to_rust(env: JniEnv, jstr: JString) -> String {
    if env.is_null() || jstr.is_null() {
        return String::new();
    }
    let vtable = *env;
    if vtable.is_null() {
        return String::new();
    }
    let get_len: GetStringLengthFn = std::mem::transmute(*vtable.add(SLOT_GET_STRING_LENGTH));
    let get_chars: GetStringCharsFn = std::mem::transmute(*vtable.add(SLOT_GET_STRING_CHARS));
    let release_chars: ReleaseStringCharsFn =
        std::mem::transmute(*vtable.add(SLOT_RELEASE_STRING_CHARS));

    let len = get_len(env, jstr);
    if len <= 0 {
        return String::new();
    }
    let mut is_copy: JBoolean = 0;
    let ptr = get_chars(env, jstr, &mut is_copy);
    if ptr.is_null() {
        return String::new();
    }
    let slice = std::slice::from_raw_parts(ptr, len as usize);
    let result = String::from_utf16_lossy(slice);
    release_chars(env, jstr, ptr);
    result
}

/// Converts a Rust `&str` into a Java `String` using UTF-16.
///
/// # Safety
/// `env` must be a valid `JNIEnv*` for the current thread.
pub unsafe fn rust_to_jstring(env: JniEnv, s: &str) -> JString {
    if env.is_null() {
        return std::ptr::null_mut();
    }
    let vtable = *env;
    if vtable.is_null() {
        return std::ptr::null_mut();
    }
    let new_string: NewStringFn = std::mem::transmute(*vtable.add(SLOT_NEW_STRING));
    let utf16: Vec<JChar> = s.encode_utf16().collect();
    let ptr = if utf16.is_empty() {
        [].as_ptr()
    } else {
        utf16.as_ptr()
    };
    new_string(env, ptr, utf16.len() as JSize)
}
