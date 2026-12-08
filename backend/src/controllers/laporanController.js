const fs = require('fs');
const path = require('path');
const ExcelJS = require('exceljs');
const PDFDocument = require('pdfkit');
const pool = require('../config/database');
const { decryptData } = require('../middleware/crypto');
const { berkasEppgbmDir } = require('../middleware/uploadMiddleware');
const {
  registerReportExportProcessor,
  enqueueReportExportJob,
  getJobStatus,
} = require('../services/queueService');

async function fetchCohortExportData({ posyanduId, periode, kategori }) {
  let whereConditions = [];
  let params = [];

  if (posyanduId) {
    whereConditions.push('a.posyandu_id = ?');
    params.push(posyanduId);
  }

  if (kategori === 'stunting') {
    whereConditions.push("h.status_stunting IN ('Stunted', 'Severely Stunted')");
  } else if (kategori === 'faltering') {
    whereConditions.push('h.indikasi_faltering = 1');
  }

  const endPeriod = periode && /^\d{4}-\d{2}$/.test(periode) ? periode : '2026-09';

  const whereSql = whereConditions.length > 0 ? 'WHERE ' + whereConditions.join(' AND ') : '';

  const [rows] = await pool.execute(
    `SELECT a.id, a.nik, a.nama_lengkap, a.jenis_kelamin,
            DATE_FORMAT(a.tanggal_lahir, '%Y-%m-%d') AS tanggal_lahir,
            a.berat_lahir, a.panjang_lahir,
            k.no_kk, k.nama_ibu, k.nama_ayah, k.alamat_domisili,
            pos.nama_posyandu,
            w.nama_desa, w.kecamatan, w.kabupaten,
            DATE_FORMAT(p.tanggal_ukur, '%Y-%m-%d') AS tanggal_ukur,
            p.berat_badan, p.tinggi_badan, p.lingkar_kepala,
            h.zscore_bbu, h.zscore_tbu, h.zscore_bbtb,
            h.status_stunting, h.status_gizi, h.indikasi_faltering
     FROM anak a
     LEFT JOIN keluarga k ON a.keluarga_id = k.id
     LEFT JOIN posyandu pos ON a.posyandu_id = pos.id
     LEFT JOIN wilayah w ON pos.wilayah_id = w.id
     LEFT JOIN pengukuran_antropometri p ON p.id = (
       SELECT p2.id FROM pengukuran_antropometri p2
       WHERE p2.anak_id = a.id AND p2.tanggal_ukur <= LAST_DAY(?)
       ORDER BY p2.tanggal_ukur DESC, p2.id DESC LIMIT 1
     )
     LEFT JOIN hasil_analisis_gizi h ON h.pengukuran_id = p.id
     ${whereSql}
     ORDER BY pos.nama_posyandu ASC, a.nama_lengkap ASC`,
    [`${endPeriod}-01`, ...params]
  );

  const enriched = rows.map((r, index) => {
    const tglLahir = new Date(r.tanggal_lahir);
    const tglRef = r.tanggal_ukur ? new Date(r.tanggal_ukur) : new Date(`${endPeriod}-25`);
    const usiaBulan = Math.max(
      0,
      Math.floor((tglRef.getTime() - tglLahir.getTime()) / (1000 * 60 * 60 * 24 * 30.4375))
    );

    let intervensi = 'Pemantauan Rutin & Konseling ASI/MPASI';
    if (r.status_stunting === 'Severely Stunted') {
      intervensi = 'Rujukan Puskesmas & PMT Pemulihan 90 Hari';
    } else if (r.status_stunting === 'Stunted') {
      intervensi = 'Pemberian MPASI Protein Hewani Tinggi & Kunjungan Rumah';
    } else if (r.indikasi_faltering === 1) {
      intervensi = 'Edukasi Gizi (Kenaikan BB Tidak Memadai / T)';
    }

    return {
      no: index + 1,
      ...r,
      nik: r.nik ? decryptData(r.nik) : r.nik,
      no_kk: r.no_kk ? decryptData(r.no_kk) : r.no_kk,
      usia_bulan: usiaBulan,
      rekomendasi_intervensi: intervensi,
    };
  });

  return enriched;
}

function buildPdfReportStream(doc, { data, periode }) {
  const totalBalita = data.length;
  const totalStunted = data.filter((d) => d.status_stunting === 'Stunted').length;
  const totalSeverely = data.filter((d) => d.status_stunting === 'Severely Stunted').length;
  const totalFaltering = data.filter((d) => d.indikasi_faltering === 1).length;
  const prevalensi = totalBalita > 0
    ? (((totalStunted + totalSeverely) / totalBalita) * 100).toFixed(2)
    : '0.00';

  doc
    .font('Helvetica-Bold')
    .fontSize(14)
    .fillColor('#0C2E28')
    .text('PEMERINTAH KABUPATEN PROBOLINGGO — DINAS KESEHATAN', { align: 'center' });

  doc
    .font('Helvetica-Bold')
    .fontSize(12)
    .fillColor('#0C2E28')
    .text('UPTD PUSKESMAS DRINGU — SURVEILANS KLINIS GIZI & STUNTING (e-PPGBM)', { align: 'center' });

  doc
    .font('Helvetica')
    .fontSize(9)
    .fillColor('#475569')
    .text('Jl. Raya Dringu No. 45, Kec. Dringu, Kabupaten Probolinggo, Jawa Timur | Standar Antropometri Kemenkes RI', { align: 'center' });

  doc.moveDown(0.5);
  doc.moveTo(36, doc.y).lineTo(806, doc.y).lineWidth(1.5).strokeColor('#0C2E28').stroke();
  doc.moveDown(0.8);

  const summaryY = doc.y;
  doc
    .font('Helvetica-Bold')
    .fontSize(10)
    .fillColor('#0F172A')
    .text(`Periode Laporan: ${periode}`, 36, summaryY)
    .text(`Total Sasaran: ${totalBalita} Balita`, 210, summaryY)
    .fillColor('#C85A32')
    .text(`Prevalensi Stunting: ${prevalensi}% (${totalStunted} Stunted, ${totalSeverely} Severely)`, 380, summaryY)
    .text(`Kasus Faltering (T/2T): ${totalFaltering} Balita`, 650, summaryY);

  doc.moveDown(1.2);

  const colX = [36, 62, 175, 290, 315, 355, 465, 515, 560, 610, 660];
  const colWidths = [26, 113, 115, 25, 40, 110, 50, 45, 50, 50, 146];
  const colHeaders = [
    'No',
    'NIK Balita',
    'Nama Balita',
    'JK',
    'Usia',
    'Posyandu',
    'BB (kg)',
    'TB (cm)',
    'Z TB/U',
    'Z BB/U',
    'Status Klinis',
  ];

  const drawTableHeader = (yPos) => {
    doc.rect(36, yPos, 770, 20).fill('#0C2E28');
    doc.font('Helvetica-Bold').fontSize(8.5).fillColor('#FFFFFF');
    colHeaders.forEach((h, i) => {
      doc.text(h, colX[i] + 4, yPos + 6, { width: colWidths[i] - 8, align: i >= 6 && i <= 9 ? 'right' : 'left' });
    });
    return yPos + 20;
  };

  let currentY = drawTableHeader(doc.y);

  data.forEach((row, idx) => {
    if (currentY > 490) {
      doc.addPage({ size: 'A4', layout: 'landscape', margin: 36 });
      currentY = drawTableHeader(36);
    }

    const isRisk = row.status_stunting === 'Stunted' || row.status_stunting === 'Severely Stunted';
    const bgFill = isRisk ? '#FAECE7' : (idx % 2 === 0 ? '#FFFFFF' : '#F8FAFC');

    doc.rect(36, currentY, 770, 18).fill(bgFill);
    doc.rect(36, currentY, 770, 18).lineWidth(0.4).strokeColor('#E2E8F0').stroke();

    const statusLabel = row.status_stunting
      ? `${row.status_stunting}${row.indikasi_faltering ? ' + T/2T' : ''}`
      : 'Normal';

    const cells = [
      String(row.no),
      row.nik || '-',
      row.nama_lengkap,
      row.jenis_kelamin,
      `${row.usia_bulan} bln`,
      row.nama_posyandu || '-',
      row.berat_badan !== null ? Number(row.berat_badan).toFixed(2) : '-',
      row.tinggi_badan !== null ? Number(row.tinggi_badan).toFixed(2) : '-',
      row.zscore_tbu !== null ? Number(row.zscore_tbu).toFixed(2) : '-',
      row.zscore_bbu !== null ? Number(row.zscore_bbu).toFixed(2) : '-',
      statusLabel,
    ];

    cells.forEach((val, i) => {
      doc
        .font(i >= 6 && i <= 9 ? 'Courier-Bold' : (i === 10 && isRisk ? 'Helvetica-Bold' : 'Helvetica'))
        .fontSize(8)
        .fillColor(i === 10 && isRisk ? '#C85A32' : '#0F172A')
        .text(val, colX[i] + 4, currentY + 5, {
          width: colWidths[i] - 8,
          align: i >= 6 && i <= 9 ? 'right' : 'left',
          lineBreak: false,
        });
    });

    currentY += 18;
  });

  if (currentY > 450) {
    doc.addPage({ size: 'A4', layout: 'landscape', margin: 36 });
    currentY = 48;
  } else {
    currentY += 20;
  }

  doc
    .font('Helvetica')
    .fontSize(9)
    .fillColor('#0F172A')
    .text(`Probolinggo, ${new Date().toLocaleDateString('id-ID', { day: '2-digit', month: 'long', year: 'numeric' })}`, 580, currentY);

  doc
    .font('Helvetica-Bold')
    .text('Kepala UPTD Puskesmas Dringu', 580, currentY + 14);

  doc
    .font('Helvetica-Bold')
    .text('dr. Siti Aminah, M.Kes', 580, currentY + 60)
    .font('Helvetica')
    .fontSize(8)
    .fillColor('#475569')
    .text('NIP. 19820415 200902 2 004', 580, currentY + 72);

  doc.end();
}

registerReportExportProcessor(async (payload) => {
  const { posyanduId = '', periode = '2026-09', kategori = 'semua' } = payload;
  const data = await fetchCohortExportData({ posyanduId, periode, kategori });
  const filename = `Berita_Acara_Surveilans_Stunting_${periode}_${Date.now()}.pdf`;
  const outputPath = path.join(berkasEppgbmDir, filename);

  await new Promise((resolve, reject) => {
    const doc = new PDFDocument({ size: 'A4', layout: 'landscape', margin: 36 });
    const stream = fs.createWriteStream(outputPath);
    doc.pipe(stream);
    buildPdfReportStream(doc, { data, periode });
    stream.on('finish', resolve);
    stream.on('error', reject);
  });

  return {
    filename,
    download_url: `/public/uploads/eppgbm/${filename}`,
    total_records: data.length,
  };
});

const exportExcelEppgbm = async (req, res, next) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const posyanduId = isKader && req.user.posyandu_id ? req.user.posyandu_id : (req.query.posyandu_id || '');
    const periode = req.query.periode || '2026-09';
    const kategori = req.query.kategori || 'semua';

    const data = await fetchCohortExportData({ posyanduId, periode, kategori });

    const workbook = new ExcelJS.Workbook();
    workbook.creator = 'Sistem Surveilans Gizi TumbuhSehat - Puskesmas Dringu';
    workbook.created = new Date();

    const sheet = workbook.addWorksheet('Laporan e-PPGBM', {
      views: [{ state: 'frozen', ySplit: 4 }],
    });

    sheet.mergeCells('A1:R1');
    const titleCell = sheet.getCell('A1');
    titleCell.value = 'REKAPITULASI SURVEILANS ANTROPOMETRI BALITA STANDAR e-PPGBM KEMENKES RI';
    titleCell.font = { name: 'Calibri', size: 13, bold: true, color: { argb: 'FFFFFFFF' } };
    titleCell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF0C2E28' } };
    titleCell.alignment = { vertical: 'middle', horizontal: 'center' };
    sheet.getRow(1).height = 28;

    sheet.mergeCells('A2:R2');
    const subCell = sheet.getCell('A2');
    subCell.value = `UPTD Puskesmas Dringu, Kabupaten Probolinggo | Periode: ${periode} | Kategori Filter: ${kategori.toUpperCase()} | Tanggal Cetak: ${new Date().toISOString().split('T')[0]}`;
    subCell.font = { name: 'Calibri', size: 10, italic: true, color: { argb: 'FF1E293B' } };
    subCell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFEBF2EC' } };
    subCell.alignment = { vertical: 'middle', horizontal: 'center' };
    sheet.getRow(2).height = 20;

    sheet.getRow(3).height = 8;

    const headers = [
      'No',
      'NIK Balita',
      'No. KK',
      'Nama Lengkap Balita',
      'JK',
      'Tgl Lahir',
      'Usia (Bln)',
      'Nama Ibu Kandung',
      'Posyandu / Desa',
      'Tgl Ukur',
      'BB (kg)',
      'TB/PB (cm)',
      'LK (cm)',
      'Z-Score BB/U',
      'Z-Score TB/U',
      'Z-Score BB/TB',
      'Status Stunting (TB/U)',
      'Rekomendasi Intervensi Gizi',
    ];

    const headerRow = sheet.getRow(4);
    headerRow.values = headers;
    headerRow.height = 24;

    headerRow.eachCell((cell) => {
      cell.font = { name: 'Calibri', size: 10, bold: true, color: { argb: 'FFFFFFFF' } };
      cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF0C2E28' } };
      cell.alignment = { vertical: 'middle', horizontal: 'center', wrapText: true };
      cell.border = {
        top: { style: 'thin', color: { argb: 'FFCBD5E1' } },
        left: { style: 'thin', color: { argb: 'FFCBD5E1' } },
        bottom: { style: 'medium', color: { argb: 'FF0C2E28' } },
        right: { style: 'thin', color: { argb: 'FFCBD5E1' } },
      };
    });

    data.forEach((item, idx) => {
      const rowIndex = 5 + idx;
      const row = sheet.getRow(rowIndex);

      row.values = [
        item.no,
        item.nik || '-',
        item.no_kk || '-',
        item.nama_lengkap,
        item.jenis_kelamin,
        item.tanggal_lahir,
        item.usia_bulan,
        item.nama_ibu || '-',
        `${item.nama_posyandu || '-'} (${item.nama_desa || 'Dringu'})`,
        item.tanggal_ukur || '-',
        item.berat_badan !== null ? Number(item.berat_badan) : null,
        item.tinggi_badan !== null ? Number(item.tinggi_badan) : null,
        item.lingkar_kepala !== null ? Number(item.lingkar_kepala) : null,
        item.zscore_bbu !== null ? Number(item.zscore_bbu) : null,
        item.zscore_tbu !== null ? Number(item.zscore_tbu) : null,
        item.zscore_bbtb !== null ? Number(item.zscore_bbtb) : null,
        item.status_stunting || 'Belum Diukur',
        item.rekomendasi_intervensi,
      ];

      row.height = 20;

      const isStunted = item.status_stunting === 'Stunted' || item.status_stunting === 'Severely Stunted';
      const rowBg = isStunted ? 'FFFAECE7' : (idx % 2 === 0 ? 'FFFFFFFF' : 'FFF8FAFC');

      row.eachCell({ includeEmpty: true }, (cell, colNumber) => {
        cell.font = {
          name: [2, 3, 7, 11, 12, 13, 14, 15, 16].includes(colNumber) ? 'Consolas' : 'Calibri',
          size: 10,
          bold: colNumber === 17 && isStunted,
          color: { argb: colNumber === 17 && isStunted ? 'FFC85A32' : 'FF0F172A' },
        };
        cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: rowBg } };
        cell.border = {
          top: { style: 'thin', color: { argb: 'FFE2E8F0' } },
          left: { style: 'thin', color: { argb: 'FFE2E8F0' } },
          bottom: { style: 'thin', color: { argb: 'FFE2E8F0' } },
          right: { style: 'thin', color: { argb: 'FFE2E8F0' } },
        };

        if ([1, 5, 6, 7, 10].includes(colNumber)) {
          cell.alignment = { vertical: 'middle', horizontal: 'center' };
        } else if ([11, 12, 13, 14, 15, 16].includes(colNumber)) {
          cell.alignment = { vertical: 'middle', horizontal: 'right' };
          cell.numFmt = '0.00';
        } else {
          cell.alignment = { vertical: 'middle', horizontal: 'left' };
        }
      });
    });

    const colWidths = [6, 20, 20, 26, 6, 13, 10, 22, 28, 13, 10, 12, 10, 13, 13, 13, 20, 42];
    colWidths.forEach((w, i) => {
      sheet.getColumn(i + 1).width = w;
    });

    const filename = `Laporan_ePPGBM_Puskesmas_Dringu_${periode}.xlsx`;
    res.setHeader('Content-Type', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet');
    res.setHeader('Content-Disposition', `attachment; filename="${filename}"`);

    await workbook.xlsx.write(res);
    res.end();
  } catch (error) {
    next(error);
  }
};

const exportPdfLaporan = async (req, res, next) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const posyanduId = isKader && req.user.posyandu_id ? req.user.posyandu_id : (req.query.posyandu_id || '');
    const periode = req.query.periode || '2026-09';
    const kategori = req.query.kategori || 'semua';

    if (req.query.async === '1') {
      const job = await enqueueReportExportJob({ format: 'pdf', posyanduId, periode, kategori });
      return res.status(202).json({
        sukses: true,
        pesan: 'Ekspor laporan PDF massal telah dijadwalkan ke antrean Bull Queue.',
        data: job,
      });
    }

    const data = await fetchCohortExportData({ posyanduId, periode, kategori });

    const filename = `Berita_Acara_Surveilans_Stunting_${periode}.pdf`;
    res.setHeader('Content-Type', 'application/pdf');
    res.setHeader('Content-Disposition', `attachment; filename="${filename}"`);

    const doc = new PDFDocument({
      size: 'A4',
      layout: 'landscape',
      margin: 36,
    });

    doc.pipe(res);
    buildPdfReportStream(doc, { data, periode });
  } catch (error) {
    next(error);
  }
};

const enqueuePdfExportApi = async (req, res, next) => {
  try {
    const isKader = req.user && (req.user.peran_id === 3 || req.user.nama_peran === 'Kader Posyandu');
    const posyanduId = isKader && req.user.posyandu_id
      ? req.user.posyandu_id
      : (req.body.posyandu_id || req.query.posyandu_id || '');
    const periode = req.body.periode || req.query.periode || '2026-09';
    const kategori = req.body.kategori || req.query.kategori || 'semua';

    const job = await enqueueReportExportJob({
      format: 'pdf',
      posyanduId,
      periode,
      kategori,
    });

    return res.status(202).json({
      sukses: true,
      pesan: 'Tugas ekspor PDF massal berhasil ditambahkan ke antrean Bull Queue.',
      data: job,
    });
  } catch (error) {
    next(error);
  }
};

const getExportJobStatusApi = async (req, res, next) => {
  try {
    const job = await getJobStatus(req.params.jobId);
    if (!job) {
      return res.status(404).json({
        sukses: false,
        pesan: 'Job ekspor laporan tidak ditemukan.',
      });
    }
    return res.status(200).json({
      sukses: true,
      data: job,
    });
  } catch (error) {
    next(error);
  }
};

const importBerkasEppgbm = async (req, res, next) => {
  try {
    if (!req.file) {
      return res.status(400).json({
        sukses: false,
        pesan: 'Berkas laporan e-PPGBM (berkas_eppgbm) wajib dipilih untuk diunggah.',
      });
    }

    const fileUrl = `/public/uploads/eppgbm/${req.file.filename}`;
    if (req.accepts('html') && !req.originalUrl.startsWith('/api/')) {
      return res.redirect('/laporan-web?uploaded=1');
    }

    return res.status(201).json({
      sukses: true,
      pesan: 'Berkas laporan e-PPGBM berhasil diunggah melalui Multer.',
      data: {
        nama_file_asli: req.file.originalname,
        nama_file_tersimpan: req.file.filename,
        ukuran_bytes: req.file.size,
        url_berkas: fileUrl,
        waktu_unggah: new Date().toISOString(),
      },
    });
  } catch (error) {
    next(error);
  }
};

module.exports = {
  exportExcel: exportExcelEppgbm,
  exportPdf: exportPdfLaporan,
  exportExcelEppgbm,
  exportPdfLaporan,
  enqueuePdfExportApi,
  getExportJobStatusApi,
  importBerkasEppgbm,
};
