# Third-party notices

Ritav includes the Android GGUF inference library as a Git submodule:

- **tensai-app/llama.kt** — Apache License 2.0. The pinned revision is
  `d3c306d60007a714d820cb50c76086bc07aec055`. Its license text is retained
  in `third_party/llama.kt/LICENSE`.
- **llama.cpp / ggml** — MIT License, distributed as a nested submodule by
  `tensai-app/llama.kt`. The upstream license file is retained in that
  submodule's `third_party/llama.cpp` checkout.
- **OpenCL-Headers and OpenCL-ICD-Loader** — retain their upstream license and
  attribution files in the nested submodules under
  `third_party/llama.kt/third_party/`.

The third-party runtime is kept as pinned source submodules rather than copied
into Ritav's proprietary source files. When cloning this repository for a
source build, initialize the submodules so their license files and native
sources are present. Each third-party component remains subject to its own
license; this notice does not change those terms.
