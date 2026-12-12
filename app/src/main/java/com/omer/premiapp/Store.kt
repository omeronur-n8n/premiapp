package com.omer.premiapp

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

/** Telefondaki kopya. Misafir modunda tek kaynak, girişliyken buluttaki verinin aynası. */
object LocalStore {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("premi_subs", Context.MODE_PRIVATE)

    fun load(ctx: Context): List<Sub> {
        val raw = sp(ctx).getString("subs", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val map = o.keys().asSequence().associateWith { k -> if (o.isNull(k)) null else o.get(k) }
                Sub.fromMap(o.getString("id"), map)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, subs: List<Sub>) {
        val arr = JSONArray()
        subs.forEach { s ->
            val o = JSONObject()
            o.put("id", s.id)
            s.toMap().forEach { (k, v) -> o.put(k, JSONObject.wrap(v) ?: JSONObject.NULL) }
            arr.put(o)
        }
        sp(ctx).edit().putString("subs", arr.toString()).apply()
    }

    fun clear(ctx: Context) = sp(ctx).edit().remove("subs").apply()
}

object Repo {
    private lateinit var app: Context
    private val _subs = MutableStateFlow<List<Sub>>(emptyList())
    val subs: StateFlow<List<Sub>> = _subs
    private var listener: ListenerRegistration? = null

    fun init(ctx: Context) {
        app = ctx.applicationContext
        _subs.value = sorted(LocalStore.load(app))
        Auth.uid(app)?.let { attach(it) }
    }

    private fun sorted(l: List<Sub>) = l.sortedBy { it.nextPayment() }

    private fun col(uid: String): CollectionReference =
        FirebaseFirestore.getInstance().collection("users").document(uid).collection("subs")

    private fun publish(list: List<Sub>) {
        _subs.value = sorted(list)
        LocalStore.save(app, list)
        Reminders.rescheduleAll(app)
        Reminders.checkBudget(app, list)
        SubsWidget.updateAll(app)
    }

    /** Buluttaki listeyi canlı dinle. */
    fun attach(uid: String) {
        if (FirebaseApp.getApps(app).isEmpty()) return
        listener?.remove()
        listener = col(uid).addSnapshotListener { snap, _ ->
            if (snap != null) {
                publish(snap.documents.mapNotNull { d -> d.data?.let { Sub.fromMap(d.id, it) } })
            }
        }
    }

    fun detach() {
        listener?.remove()
        listener = null
    }

    fun upsert(input: Sub) {
        val old = _subs.value.firstOrNull { it.id == input.id }
        // Tutar değiştiyse (aynı para birimi) zam/indirim olarak geçmişe yaz.
        val sub = if (old != null && old.currency == input.currency && kotlin.math.abs(old.amount - input.amount) > 0.004) {
            input.copy(
                priceHistory = old.priceHistory +
                    PriceChange(java.time.LocalDate.now().toEpochDay(), old.amount, input.amount, input.currency)
            )
        } else input
        publish(_subs.value.filter { it.id != sub.id } + sub)
        Auth.uid(app)?.let { col(it).document(sub.id).set(sub.toMap()) }
    }

    fun delete(id: String) {
        publish(_subs.value.filter { it.id != id })
        Auth.uid(app)?.let { col(it).document(id).delete() }
    }

    /** Misafirken eklenenleri giriş yapılan hesaba taşı, sonra buluta bağlan. */
    suspend fun onSignedIn(uid: String) {
        val guest = LocalStore.load(app)
        for (s in guest) {
            runCatching { col(uid).document(s.id).set(s.toMap()).await() }
        }
        attach(uid)
    }

    fun onSignedOut() {
        detach()
        LocalStore.clear(app)
        _subs.value = emptyList()
    }
}
