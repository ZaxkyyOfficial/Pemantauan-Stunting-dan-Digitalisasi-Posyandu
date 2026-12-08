package com.tumbuhsehat.posyandu.ui.kms

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.tumbuhsehat.posyandu.TumbuhSehatApp
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.local.entity.AntreanSyncEntity
import com.tumbuhsehat.posyandu.data.local.entity.RekomendrasiDiberikanEntity
import com.tumbuhsehat.posyandu.databinding.BottomSheetMpasiDetailBinding
import com.tumbuhsehat.posyandu.worker.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MpasiDetailBottomSheetFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetMpasiDetailBinding? = null
    private val binding get() = _binding!!

    private var resep: ResepMpasi? = null
    private var anakId: Int = -1

    companion object {
        const val TAG = "MpasiDetailBottomSheetFragment"
        private const val ARG_ANAK_ID = "arg_anak_id"

        fun newInstance(resep: ResepMpasi, anakId: Int): MpasiDetailBottomSheetFragment {
            return MpasiDetailBottomSheetFragment().apply {
                this.resep = resep
                arguments = Bundle().apply {
                    putInt(ARG_ANAK_ID, anakId)
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetMpasiDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        anakId = arguments?.getInt(ARG_ANAK_ID, -1) ?: -1

        val r = resep ?: return

        binding.tvSheetNamaResep.text = r.nama
        binding.tvSheetRentangUsia.text = r.rentangUsia
        binding.tvSheetDeskripsi.text = r.deskripsi
        binding.tvSheetBahanUtama.text = r.bahanUtama
        binding.tvSheetKalori.text = String.format(Locale.US, "%d kkal", r.kalori)
        binding.tvSheetProtein.text = String.format(Locale.US, "%.2f g", r.protein)
        binding.tvSheetZatBesi.text = String.format(Locale.US, "%.2f mg", r.zatBesi)
        binding.tvSheetSeng.text = String.format(Locale.US, "%.2f mg", r.seng)
        binding.tvSheetCaraOlah.text = r.caraOlah

        binding.btnKirimRekomendasi.setOnClickListener {
            simpanRekomendasi(r)
        }
    }

    private fun simpanRekomendasi(r: ResepMpasi) {
        if (anakId <= 0) {
            Toast.makeText(requireContext(), "Data anak tidak valid.", Toast.LENGTH_SHORT).show()
            return
        }

        val appContext = requireContext().applicationContext
        val db = TumbuhSehatApp.instance.database
        val dao = db.rekomendasiDiberikanDao()
        val antreanDao = db.antreanSyncDao()
        val session = SessionManager(appContext)
        val tanggalRekomendasi = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        val kaderId = if (session.kaderId > 0) session.kaderId else null
        val catatanText = "Rekomendasi MPASI diberikan saat sesi posyandu."

        val entity = RekomendrasiDiberikanEntity(
            anakId = anakId,
            resepId = r.id,
            namaResep = r.nama,
            tanggalRekomendasi = tanggalRekomendasi,
            kaderId = kaderId,
            catatan = catatanText,
            isSynced = false
        )

        CoroutineScope(Dispatchers.IO).launch {
            val insertedId = dao.insert(entity).toInt()
            val payloadJson = JSONObject().apply {
                put("anak_id", anakId)
                put("resep_id", r.id)
                put("nama_resep", r.nama)
                put("tanggal_rekomendasi", tanggalRekomendasi)
                if (kaderId != null) put("kader_id", kaderId)
                put("catatan", catatanText)
            }.toString()

            antreanDao.insert(
                AntreanSyncEntity(
                    namaTabel = "rekomendasi_diberikan",
                    idReferensi = insertedId,
                    aksi = "INSERT",
                    dataJson = payloadJson,
                    statusSync = "Pending",
                    createdAt = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                )
            )
            try {
                SyncWorker.enqueueOneTimeSync(appContext)
            } catch (_: Exception) {}

            withContext(Dispatchers.Main) {
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        "Rekomendasi \"${r.nama}\" dicatat ke Buku KIA.",
                        Toast.LENGTH_LONG
                    ).show()
                    dismiss()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
