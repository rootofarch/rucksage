# İlk ölçüm (Rucksack 0.14.0, 1 Ocak 2027)

Uygulamanın tanıma yöntemini masaüstünde tekrarlar: orta kırpma, 224 px, BioCLIP 2 int8, tür tablosu, ülke +3 / kıta +1,5.

```
pip install onnxruntime numpy pillow requests
curl -L -o m.onnx https://huggingface.co/chichama/bioclip-2-onnx-int8/resolve/aedd6fb54160bdca757abb027993744604f55323/bioclip2-image-int8.onnx
python 1_fetch.py         # iNaturalist fotoğrafları (rastgele seçim: her çalıştırmada farklı set)
python 2_run.py           # tanıma -> res.json, F.npy
python 3_report.py        # doğruluk ve kaçırılan uyarılar
python 4_warning_rules.py # farklı uyarı kuralları
python 5_multi_photo.py   # çoklu fotoğraf
```

Betikler bu klasörden çalıştırılır ve uygulamanın verisini bir üst klasörde arar. Başka bir sürümü ölçmek için `RUCKSAGE_SRC=/yol` ver.
`meta.json` bu ölçümdeki fotoğrafların bağlantı, lisans ve atıflarını; `res.json` tek tek sonuçları içerir. Aynı seti yeniden ölçmek için `1_fetch.py`'yi atlayıp `meta.json`'daki `url`'leri `img/<id>.jpg` olarak indir.
Fotoğraflar buraya eklenmedi, çoğu CC BY-NC lisanslı.

`res.json` Rucksack 0.14.0 verisiyle alındı. Rucksage'in güncel `species.tsv` dosyasıyla çalıştırınca uyarı oranları değişir.
