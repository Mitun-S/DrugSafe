"""Makes the app's small reading model from PP-OCRv6 tiny (PaddlePaddle, Apache 2.0).

Its last layer knows 6,906 letters. The app uses 438, so the others are cut away: half the size, less work.
    python reader/small_model.py inference.onnx inference.yml app/src/main/assets/models/rec.onnx
Source: huggingface.co/PaddlePaddle/PP-OCRv6_tiny_rec_onnx and PP-OCRv6_tiny_det_onnx (the finder is used unchanged).
"""
import ast
import hashlib
import pathlib
import sys

import numpy as np
import onnx
from onnx import numpy_helper

SOURCE = "9ef676d6ed3c88256a2d92c640c44f25b0c40947e111b14b8be8f594091563e6"


def letters(yml):
    out = []
    for line in yml.split("character_dict:\n")[1].split("\n"):
        if not line.startswith("  - "):
            break
        v = line[4:]
        if len(v) > 1 and v[0] == "'":
            v = v[1:-1].replace("''", "'")
        elif len(v) > 1 and v[0] == '"':
            v = ast.literal_eval(v)
        out.append(v)
    return ["\0", *out, " "]


def main(source, yml, target):
    data = pathlib.Path(source).read_bytes()
    assert hashlib.sha256(data).hexdigest() == SOURCE, "another file than the one that was tested"
    model = onnx.load_from_string(data)
    theirs = letters(pathlib.Path(yml).read_text(encoding="utf8"))
    ours = (pathlib.Path(__file__).parent / "src/main/resources/letters.txt").read_text(encoding="utf8").split("\n")
    at = {c: i for i, c in enumerate(theirs)}
    for t in model.graph.initializer:
        if t.name in ("linear_1.w_0", "linear_1.b_0"):
            a = numpy_helper.to_array(t)
            assert a.shape[-1] == len(theirs)
            b = np.full((*a.shape[:-1], len(ours)), -30 if a.ndim == 1 else 0, a.dtype)  # -30: a letter it never learned
            for k, c in enumerate(ours):
                j = 0 if k == 0 else at.get(c)
                if j is not None:
                    b[..., k] = a[..., j]
            t.CopyFrom(numpy_helper.from_array(b, t.name))
    model.graph.output[0].type.tensor_type.shape.dim[2].dim_value = len(ours)
    del model.graph.value_info[:]
    onnx.checker.check_model(model)
    onnx.save(model, target)


if __name__ == "__main__":
    main(*sys.argv[1:])
