"""xmm registers in C locals: only where it saves more than the calls cost."""
from tools.recomp.translator import _localize_registers


def _fn(*body):
    return ["void sub_00010000(void)", "{", "    RECOMP_PREEMPT();", *body, "}"]


def test_float_code_keeps_xmm_in_locals_and_returns_it():
    out = "\n".join(_localize_registers(_fn(
        "    xmm0 = XMM_SCALAR(MEMF(ecx)); xmm0.f[0] += xmm0.f[0];",
        "    return;")))
    assert "RecompXmm g_xmm0 = recomp_leaf_ld_xmm0();" in out
    assert "recomp_leaf_st_xmm0(g_xmm0); return;" in out


def test_xmm_is_stored_before_a_call_and_reloaded_after():
    out = "\n".join(_localize_registers(_fn(
        "    xmm0.f[0] = xmm0.f[0] * xmm0.f[0] + xmm0.f[0];",
        "    sub_00020000();", "    return;")))
    st, call = out.index("recomp_leaf_st_xmm0"), out.index("sub_00020000()")
    assert st < call < out.index("g_xmm0 = recomp_leaf_ld_xmm0();", call)


def test_a_function_that_mostly_calls_keeps_the_globals():
    out = "\n".join(_localize_registers(_fn(
        "    xmm0 = XMM_SCALAR(MEMF(ecx));", "    sub_00020000();", "    return;")))
    assert "g_ecx = recomp_leaf_ld_ecx()" in out
    assert "leaf_ld_xmm0" not in out
