package com.tumbuhsehat.posyandu.ui.tambah

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.tumbuhsehat.posyandu.data.local.AppDatabase
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.local.entity.AnakEntity
import com.tumbuhsehat.posyandu.data.local.entity.AntreanSyncEntity
import com.tumbuhsehat.posyandu.databinding.ActivityTambahBalitaBinding
import com.tumbuhsehat.posyandu.ui.pengukuran.InputAntropometriActivity
import com.tumbuhsehat.posyandu.worker.SyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar

class TambahBalitaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTambahBalitaBinding
    private lateinit var sessionManager: SessionManager
    private var selectedDateIso: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTambahBalitaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)

        setupToolbar()
        setupDatePicker()
        setupSubmitButton()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupDatePicker() {
        binding.etTanggalLahir.setOnClickListener {
            val calendar = Calendar.getInstance()
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH)
            val day = calendar.get(Calendar.DAY_OF_MONTH)

            val dpd = DatePickerDialog(
                this,
                { _, selYear, selMonth, selDay ->
                    val localDate = LocalDate.of(selYear, selMonth + 1, selDay)
                    selectedDateIso = localDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    val displayFormat = localDate.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
                    binding.etTanggalLahir.setText(displayFormat)
                },
                year,
                month,
                day
            )
            dpd.datePicker.maxDate = System.currentTimeMillis()
            dpd.show()
        }
    }

    private fun setupSubmitButton() {
        binding.btnSimpanBalita.setOnClickListener {
            validateAndSave()
        }
    }

    private fun validateAndSave() {
        val namaBalita = binding.etNamaBalita.text.toString().trim()
        val nikBalita = binding.etNikBalita.text.toString().trim()
        val jenisKelamin = if (binding.rbLaki.isChecked) "L" else "P"
        val beratLahirStr = binding.etBeratLahir.text.toString().trim()
        val panjangLahirStr = binding.etPanjangLahir.text.toString().trim()

        val noKk = binding.etNoKk.text.toString().trim()
        val namaIbu = binding.etNamaIbu.text.toString().trim()
        val namaAyah = binding.etNamaAyah.text.toString().trim()
        val alamat = binding.etAlamat.text.toString().trim()
        val noHp = binding.etNoHp.text.toString().trim()

        if (namaBalita.isBlank()) {
            binding.etNamaBalita.error = "Nama balita wajib diisi"
            binding.etNamaBalita.requestFocus()
            return
        }

        if (selectedDateIso.isBlank()) {
            binding.etTanggalLahir.error = "Pilih tanggal lahir balita"
            binding.etTanggalLahir.requestFocus()
            return
        }

        if (noKk.isBlank()) {
            binding.etNoKk.error = "Nomor KK wajib diisi"
            binding.etNoKk.requestFocus()
            return
        }

        if (namaIbu.isBlank()) {
            binding.etNamaIbu.error = "Nama ibu kandung wajib diisi"
            binding.etNamaIbu.requestFocus()
            return
        }

        val beratLahir = beratLahirStr.toFloatOrNull()
        val panjangLahir = panjangLahirStr.toFloatOrNull()

        binding.btnSimpanBalita.isEnabled = false
        binding.progressSimpan.visibility = View.VISIBLE

        lifecycleScope.launch {
            val db = AppDatabase.getDatabase(this@TambahBalitaActivity)
            val nowIso = Instant.now().toString()
            val posyanduId = sessionManager.posyanduId

            val insertedId = withContext(Dispatchers.IO) {
                val anakEntity = AnakEntity(
                    keluargaId = null,
                    nik = if (nikBalita.isNotBlank()) nikBalita else null,
                    namaLengkap = namaBalita,
                    jenisKelamin = jenisKelamin,
                    tanggalLahir = selectedDateIso,
                    beratLahir = beratLahir,
                    panjangLahir = panjangLahir,
                    namaIbu = namaIbu,
                    namaAyah = if (namaAyah.isNotBlank()) namaAyah else null,
                    noTelepon = if (noHp.isNotBlank()) noHp else null,
                    alamatDomisili = if (alamat.isNotBlank()) alamat else null,
                    noKk = noKk,
                    posyanduId = posyanduId,
                    isSynced = false
                )

                val localId = db.anakDao().insert(anakEntity).toInt()

                val keluargaJson = JSONObject().apply {
                    put("no_kk", noKk)
                    put("nama_ibu", namaIbu)
                    if (namaAyah.isNotBlank()) put("nama_ayah", namaAyah)
                    if (alamat.isNotBlank()) put("alamat_domisili", alamat)
                    if (noHp.isNotBlank()) put("no_telepon", noHp)
                }

                db.antreanSyncDao().insert(
                    AntreanSyncEntity(
                        namaTabel = "keluarga",
                        idReferensi = localId,
                        aksi = "INSERT",
                        dataJson = keluargaJson.toString(),
                        statusSync = "Pending",
                        createdAt = nowIso
                    )
                )

                val anakJson = JSONObject().apply {
                    if (nikBalita.isNotBlank()) put("nik", nikBalita)
                    put("nama_lengkap", namaBalita)
                    put("jenis_kelamin", jenisKelamin)
                    put("tanggal_lahir", selectedDateIso)
                    if (beratLahir != null) put("berat_lahir", beratLahir)
                    if (panjangLahir != null) put("panjang_lahir", panjangLahir)
                    put("posyandu_id", posyanduId)
                }

                db.antreanSyncDao().insert(
                    AntreanSyncEntity(
                        namaTabel = "anak",
                        idReferensi = localId,
                        aksi = "INSERT",
                        dataJson = anakJson.toString(),
                        statusSync = "Pending",
                        createdAt = nowIso
                    )
                )

                localId
            }

            try {
                SyncWorker.enqueueOneTimeSync(this@TambahBalitaActivity)
            } catch (_: Exception) {}

            binding.progressSimpan.visibility = View.GONE

            MaterialAlertDialogBuilder(this@TambahBalitaActivity)
                .setTitle("Pendaftaran Berhasil")
                .setMessage("Data $namaBalita dan keluarga tersimpan di Room DB lokal dan siap ditimbang.")
                .setPositiveButton("Timbang Sekarang") { _, _ ->
                    val intent = Intent(this@TambahBalitaActivity, InputAntropometriActivity::class.java).apply {
                        putExtra(InputAntropometriActivity.EXTRA_ANAK_ID, insertedId)
                        putExtra("extra_anak_id", insertedId)
                    }
                    startActivity(intent)
                    finish()
                }
                .setNegativeButton("Selesai") { _, _ ->
                    finish()
                }
                .setCancelable(false)
                .show()
        }
    }
}
