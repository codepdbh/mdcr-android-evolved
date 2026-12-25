"""xdis.py ADDR [N] | xref VALUE | str ADDR : mira el XBE (x86) sin pasar por el C levantado."""
import sys, struct, re
from capstone import Cs, CS_ARCH_X86, CS_MODE_32
d = open('game-remix-eur/default.xbe', 'rb').read()
base, = struct.unpack_from('<I', d, 0x104); n, sh = struct.unpack_from('<II', d, 0x11c)
S = [struct.unpack_from('<5I', d, sh - base + i * 56)[1:] for i in range(n)]
def off(a):
    for v, vs, ro, rs in S:
        if v <= a < v + rs: return ro + a - v
def va(o):
    for v, vs, ro, rs in S:
        if ro <= o < ro + rs: return v + o - ro
def cstr(a):
    o = off(a)
    if o is None: return None
    s = d[o:o + 80].split(b'\0')[0]
    return s.decode('latin1') if len(s) > 2 and all(32 <= c < 127 for c in s) else None
if __name__ == '__main__':
    if sys.argv[1] == 'xref':
        v = int(sys.argv[2], 16); b = struct.pack('<I', v)
        print('abs', [hex(va(m.start()) or 0) for m in re.finditer(re.escape(b), d)])
        o0, (v0, vs, ro, rs) = 0, S[0]
        for o in range(ro, ro + rs - 5):
            if d[o] in (0xE8, 0xE9) and (v0 + o - ro + 5 + struct.unpack_from('<i', d, o + 1)[0]) == v: print('call', hex(v0 + o - ro))
    elif sys.argv[1] == 'str': print(cstr(int(sys.argv[2], 16)))
    else:
        a = int(sys.argv[1], 16); k = int(sys.argv[2]) if len(sys.argv) > 2 else 60
        for i in Cs(CS_ARCH_X86, CS_MODE_32).disasm(d[off(a):off(a) + k * 8], a, k):
            t = ''
            for h in re.findall(r'0x[0-9a-f]{5,8}', i.op_str):
                s = cstr(int(h, 16)); t = f'  ; "{s}"' if s and not i.mnemonic.startswith(('call', 'j')) else t
            print(f'{i.address:06X} {i.mnemonic} {i.op_str}{t}')
