# Bundled proot (arm64-v8a)

Ainux runs its Linux rootfs through [proot](https://proot-me.github.io/) because Android does not
allow unprivileged `chroot`. The binaries are committed here instead of being downloaded at
runtime, so a fresh install works offline and the runtime never depends on a third-party mirror.

| APK file              | Source                                                       |
| --------------------- | ------------------------------------------------------------ |
| `libproot.so`         | `proot_5.1.107.105_aarch64.deb` → `usr/bin/proot` (patched)   |
| `libprootloader.so`   | `proot_5.1.107.105_aarch64.deb` → `usr/libexec/proot/loader`  |
| `libtalloc.so`        | `libtalloc_2.5.0_aarch64.deb` → `usr/lib/libtalloc.so.2.5.0`  |
| `libandroid-shmem.so` | `libandroid-shmem_0.7_aarch64.deb` → `usr/lib/libandroid-shmem.so` |

Packages were downloaded from the Tsinghua Termux mirror
(`https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main/`) with these SHA-256 values:

```
da329490a50b9708d3be17357013cb3cd1c20b84c1849b51d437cb19ea2b1439  proot_5.1.107.105_aarch64.deb
556591f43bb773ad8777e1a29522640866a55f95dab71914418b94a8c58ad5a7  libtalloc_2.5.0_aarch64.deb
0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6  libandroid-shmem_0.7_aarch64.deb
```

## Why the file names are rewritten

Android 10+ (W^X) only allows `execve()` from the app's `nativeLibraryDir`, and the package manager
only extracts files named `lib*.so` from `jniLibs`. Every executable is therefore renamed to fit
that pattern. `ProotRuntime` points proot at its loader with `PROOT_LOADER` and at the dependencies
with `LD_LIBRARY_PATH`, both pointing into `nativeLibraryDir`.

## The one binary patch

`proot` links against `libtalloc.so.2`, but a versioned file name is not extracted from `jniLibs`.
The dynamic string table entry `libtalloc.so.2\0` was changed in place to `libtalloc.so\0\0\0`, and
the library is shipped as `libtalloc.so`. No other bytes were modified.
