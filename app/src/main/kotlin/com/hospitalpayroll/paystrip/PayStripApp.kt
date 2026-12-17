package com.hospitalpayroll.paystrip

import android.app.Application
import com.hospitalpayroll.paystrip.data.db.PayStripRealmDb
import com.hospitalpayroll.paystrip.data.repository.PayrollRepository
import com.hospitalpayroll.paystrip.data.security.KeystoreCryptoHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PayStripApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var repository: PayrollRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val crypto = KeystoreCryptoHelper(this)
        val realm = PayStripRealmDb.getInstance(this, crypto)
        repository = PayrollRepository(this, realm, crypto)
        applicationScope.launch {
            repository.initialize()
        }
    }
}
