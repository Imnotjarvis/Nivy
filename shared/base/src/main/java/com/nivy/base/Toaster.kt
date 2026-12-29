package com.nivy.base

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.threading.DispatchersProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject

class Toaster @Inject constructor(
    @ApplicationContext
    private val context: Context,
    private val resourceProvider: ResourceProvider,
    private val dispatchers: DispatchersProvider,
) {
    suspend fun show(@StringRes messageId: Int, vararg args: Any) {
        show(resourceProvider.getString(messageId, *args))
    }

    suspend fun show(message: String) {
        withContext(dispatchers.main) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
}
