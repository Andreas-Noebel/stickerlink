Opus 1.6.1 without changes, from https://downloads.xiph.org/releases/opus/opus-1.6.1.tar.gz
(SHA-256 `6ffcb593207be92584df15b32466ed64bbec99109f007c82205f0194572411a1`).

To update it, replace the files in this folder with those of the new version. Only the generic code
with floating point numbers is included: the sources from `CELT_SOURCES`, `SILK_SOURCES`,
`SILK_SOURCES_FLOAT`, `OPUS_SOURCES` and `OPUS_SOURCES_FLOAT` in the `.mk` files, the headers next to
them, `include` and the license files. It is built by the `CMakeLists.txt` in the folder above.
