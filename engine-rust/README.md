# Rust engine integration (planned)

This directory reserves the boundary for a future Rust-based Roblox serialization engine.

The Android starter deliberately does not claim to decode binary RBXM/RBXL. Before integrating
Rust through JNI/UniFFI, select a maintained parser, verify its license and format coverage,
and build a corpus of Roblox-generated fixtures. The required engine API should eventually expose:

- inspect(bytes) -> document metadata and Instance tree
- decode_binary(bytes) -> structured place/model
- encode_binary(document) -> bytes
- decode_xml(bytes) / encode_xml(document)
- lossless round-trip tests for unknown properties and tags

Keep the Kotlin UI independent from the serialization implementation.
