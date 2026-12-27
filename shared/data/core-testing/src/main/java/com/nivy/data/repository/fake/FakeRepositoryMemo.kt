package com.nivy.data.repository.fake

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.DataObserver
import kotlinx.coroutines.CoroutineScope
import com.nivy.data.repository.RepositoryMemoFactory

fun fakeRepositoryMemoFactory(
    dataObserver: DataObserver = DataObserver(),
): RepositoryMemoFactory = RepositoryMemoFactory(
    dataObserver = dataObserver,
    dispatchers = TestDispatchersProvider,
    appScope = CoroutineScope(TestDispatchersProvider.main),
)
