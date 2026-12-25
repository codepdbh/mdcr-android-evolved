"""ctx_regs.py GEN_DIR: name the per-thread register block (xboxrecomp/src/kernel/recomp_ctx.h)
in the few lifted functions that use a register without keeping it in a C local.

The translator's locals shadow the globals by name, so in generated code g_eax & co. cannot be
macros. Functions without the local get RECOMP_R_<reg>, which recomp_types.h defines as the plain
name where registers are __thread and as the block's field on Android. Idempotent; run by regen.sh.
"""
import glob, re, sys

REGS = 'eax ecx edx ebx esp esi edi'.split() + [f'{k}{i}' for k in ('mm', 'xmm') for i in range(8)]
FN = re.compile(r'^void \w+\(void\)[ \t]*\r?\n\{.*?^\}|^void \w+\(void\) \{[^\n]*\}', re.M | re.S)
total = 0

def fix(m):
    global total
    body = m[0]
    for r in REGS:
        if re.search(rf'\bg_{r} = recomp_leaf_ld_{r}\(\)', body):
            continue
        code = re.sub(r'/\*.*?\*/', '', body, flags=re.S)
        if not re.search(rf'\b(g_)?{r}\b', code):
            continue
        body = re.sub(rf'\b(g_)?{r}\b(?![^\n]*\*/)|\b(g_)?{r}\b(?=[^\n]*/\*)', f'RECOMP_R_{r}', body)
        total += 1
    return body

for f in glob.glob(sys.argv[1] + '/*.c'):
    s = open(f, encoding='utf8', newline='').read()
    t = FN.sub(fix, s)
    if t != s:
        open(f, 'w', encoding='utf8', newline='').write(t)
print(f'ctx_regs: {total} register uses named in functions without a local')
