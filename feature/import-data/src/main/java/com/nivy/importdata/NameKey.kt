package com.nivy.importdata

/** How an import matches names: whatever the case and the spaces around them. */
internal fun nameKey(name: String): String = name.trim().lowercase()
