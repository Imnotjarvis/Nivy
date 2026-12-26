package com.nivy.base.model

import androidx.annotation.Keep

/**
 * How the app writes numbers, chosen in the settings: as the phone's language does ([PHONE]), or with
 * the separators named here whatever its language is. The name is the sign before the decimals; the
 * one between thousands goes with it: 1.234,56 in [COMMA], 1,234.56 in [POINT].
 */
@Keep
enum class NumberDisplayFormat {
    PHONE,
    COMMA,
    POINT;

    companion object {
        val Default = PHONE
    }
}
