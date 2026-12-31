# The two small networks in the app

| File | From | Licence | Changed by us |
|---|---|---|---|
| `app/src/main/assets/models/det.onnx` finds lines | PP-OCRv6 tiny, PaddlePaddle | Apache 2.0 | no |
| `reader/models/rec_untouched.onnx` reads lines | PP-OCRv6 tiny, PaddlePaddle | Apache 2.0 | letters cut to 438 (`reader/small_model.py`), the numbers inside are the original ones |
| `app/src/main/assets/models/rec.onnx` reads lines, **in the app** | the file above | Apache 2.0 | trained further (`reader/tune.py`, setting c, GitHub run 52962434909) |

Learned from: 3,033 cut lines of the learning part of ExpDate, "Products-Real" (Seker and Ahn 2022, CC BY 4.0), and 33,995 made lines. The photos are not in this repository.
Not learned from: 200 photos kept aside, the 665 exam photos, the made packs of set S, any pack of our own.

sha256 `rec.onnx` 827f66c56aea029370b4e0a07502db00171fc1aa852189a2ea3d45a5f6313674
sha256 `rec_untouched.onnx` 659d4217c425c5940af557cfda59f9f14672be760f99d46e12387aeb661593eb
