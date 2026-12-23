package com.nivy.balance.detail

import com.nivy.base.time.impl.TestTimeConverter

/** The links of a panel drawn on its own, over the period [named]: they open nothing. */
internal fun MonthDetail.links(named: String) =
    MonthLinks(detail = this, named = named, converter = TestTimeConverter(), open = {})
