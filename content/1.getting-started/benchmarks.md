---
title: Benchmarks
description: Performance metrics for JNI calls and Lua/JVM comparisons.
navigation:
  title: Benchmarks
  order: 3
---

# Benchmarks
::hatnote[The measurements are from an earlier Core build on 32-bit Linux SRCDS with Java 21.]
::

The Heavy profile recorded 200 ticks per drop after the warm-up.

## Results
| Operation                         |  Average   |        P95 |
| :-------------------------------- | ---------: | ---------: |
| JNI Empty Callback                |   0.265 µs |   0.430 µs |
| JNI Addition                      |   0.328 µs |   0.546 µs |
| JNI Uppercase, 21 B               |   0.855 µs |   1.299 µs |
| JNI Uppercase, 4 KiB              |   6.003 µs |  10.010 µs |
| Lua Xorshift, 200.000 Iterationen | 271.525 µs | 337.866 µs |
| JVM Xorshift, 200.000 Iterationen | 281.243 µs | 315.725 µs |

::info-box{type="info"}
A batch of 1,024 JNI additions took up to **0.583 ms** of the 15-ms tick budget.
::

## Classification

::accordion
    :::div{title="JNI Overhead"}
    
    Simple JNI calls (empty callback, addition) take on the order of sub-microseconds and are negligible during normal module use.
    
    :::

    :::div{title="String Processing"}
    
    The costs increase with the amount of data: A 4-KiB string requires about 7 times the resources of a 21-byte string. For large or frequent string operations, this should be considered in tick budget planning.
    
    :::

    :::div{title="Lua vs. JVM"}

    For CPU-intensive calculations (Xorshift example), Lua and JVM are in a similar order of magnitude. The advantage of gmod-kt lies primarily in the language and the ecosystem of Kotlin, not in raw performance of individual calculations.
    
    :::
::

---
::info-box{type="alert"}
These figures are from a **previous** Core build and are intended as a rough guide, not as a guarantee for current builds or other hardware.
###
If you find that the performance of your module is insufficient, please [open an issue](https://github.com/feeeedox/gmod-kt/issues) with a description of the problem and the hardware used. We will investigate and provide guidance.
::
---
