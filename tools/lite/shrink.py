"""Makes the trained small model fit for the phone: int8 weights for all matrix products, ranges measured per photo.
Static int8 (ranges fixed beforehand) was tried too and changed the vectors much more: 0.960 instead of 0.986 similarity.
  python3 tools/lite/shrink.py student.onnx <folder with photos> model.onnx"""
import glob, os, sys, time
import numpy as np, onnxruntime as ort
from PIL import Image
from onnxruntime.quantization import QuantType, quantize_dynamic
from onnxruntime.quantization.shape_inference import quant_pre_process
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)) + "/../../benchmark/v3"); import identify as app
src, photos, out = sys.argv[1:4]; pre = out + ".pre"; quant_pre_process(src, pre, skip_symbolic_shape=True)
quantize_dynamic(pre, out, op_types_to_quantize=["MatMul", "Gemm"], per_channel=True, weight_type=QuantType.QInt8)
a, b = ort.InferenceSession(pre), ort.InferenceSession(out); files = sorted(glob.glob(photos + "/*.jpg"))[-100:]; t = time.time()
Q = np.stack([app.embed(b, Image.open(f)) for f in files]); t = (time.time() - t) / len(files); R = np.stack([app.embed(a, Image.open(f)) for f in files]); c = (Q * R).sum(1)
print(f"{os.path.getsize(src) / 1e6:.1f} -> {os.path.getsize(out) / 1e6:.1f} MB, {t * 1000:.0f} ms a photo here, same as before: mean {c.mean():.4f}, worst {c.min():.4f}"); os.remove(pre)
