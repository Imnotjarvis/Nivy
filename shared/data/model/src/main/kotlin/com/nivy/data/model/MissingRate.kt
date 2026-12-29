package com.nivy.data.model

import com.nivy.data.model.primitive.AssetCode

/**
 * The rate, [from] one base currency [to] the next, that the change between them was made without, as there was
 * none to be had: the amounts in the first kept their numbers.
 */
data class MissingRate(val from: AssetCode, val to: AssetCode)
