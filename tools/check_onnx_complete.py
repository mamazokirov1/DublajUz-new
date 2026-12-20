#!/usr/bin/env python3
"""ONNX fayl to'liq (uzilmagan) ekanini tekshiradi: protobuf maydonlarini boshidan oxirigacha yuradi.
Ishlatish: python3 tools/check_onnx_complete.py fayl.onnx   (chiqish kodi 0 = to'liq)."""
import sys


def varint(b, i):
    r = s = 0
    while True:
        c = b[i]
        i += 1
        r |= (c & 0x7F) << s
        s += 7
        if not c & 0x80:
            return r, i


def main(path):
    with open(path, "rb") as f:
        d = f.read()
    i = 0
    try:
        while i < len(d):
            key, i = varint(d, i)
            wire = key & 7
            if wire == 0:
                _, i = varint(d, i)
            elif wire == 2:
                n, i = varint(d, i)
                i += n
            elif wire == 1:
                i += 8
            elif wire == 5:
                i += 4
            else:
                print(f"XATO: noto'g'ri protobuf ({wire}) {i} baytda")
                return 1
    except IndexError:
        print("XATO: fayl oxiri kutilmaganda tugadi (uzilgan)")
        return 1
    if i != len(d):
        print(f"XATO: fayl uzilgan: {len(d)} bayt bor, kamida {i} bayt kerak")
        return 1
    print(f"OK: {len(d)} bayt, protobuf to'liq")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
