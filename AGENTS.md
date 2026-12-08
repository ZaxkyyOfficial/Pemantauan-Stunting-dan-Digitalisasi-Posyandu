# AGENTS.md - MANDATORY AGENT EXECUTION DIRECTIVE
> TumbuhSehat Posyandu & Clinical Surveillance Ecosystem (Express.js & Android Kotlin)

Setiap Agent yang membaca repositori ini WAJIB mematuhi seluruh klausul di bawah ini sebelum mengeksekusi, memodifikasi, atau merefaktor kode. Pelanggaran terhadap klausul ini dianggap kegagalan implementasi (FAIL).

---

## 1. Zero AI-Slop Code & Comment Hygiene
Patuhi standar `.agents/skills/antislop-code/SKILL.md` dan aturan inti R-31:
- **No Decorative Separators**: Dilarang menggunakan banner atau kotak berulang (misal: `// =====`, `/* ---- */`, atau penanda ALL CAPS kosong).
- **No Restating the Obvious**: Hapus seluruh komentar yang hanya mengulang baris kode berikutnya (misal: `// inisialisasi variabel`, `// panggil fungsi`, `// cari data pengguna`).
- **No Signature Echo**: Dilarang membuat blok dokumentasi yang sekadar mengulang nama fungsi dan parameternya tanpa informasi arsitektur nyata.
- **No Workflow Narration**: Dilarang membuat komentar langkah sepele (misal: `// Langkah 1... Langkah 2...`).
- **No Decorative Emojis**: Dilarang menyematkan emoji dekoratif di dalam kode maupun komentar.
- **Preserve Critical Comments**: Pertahankan HANYA dokumentasi esensial yang tidak tampak langsung dari sintaks:
  1. Formula matematis klinis WHO Box-Cox LMS (`whoEngine.js` dan `LocalWhoCalculator.kt`).
  2. Spesifikasi kriptografi transmisi rekam medis AES-128-CBC (`crypto.js`).
  3. Logika deteksi Growth Faltering pola T/2T.

---

## 2. Clinical Editorial Minimalist UI Standard
Patuhi standar `.agents/skills/antislop-ui/SKILL.md`, `antislop-human/SKILL.md`, dan `antislop-layoutmobile/SKILL.md`:
- **Design Philosophy**: Swiss Functionalism / Clinical Editorial Minimalist. Menampilkan data medis secara presisi, padat, dan fungsional.
- **Color Discipline**:
  - Background & Surface: Solid White (`#FFFFFF`), Matte Bone (`#F8FAFC`), Slate Dark (`#1E293B`).
  - Brand & Headers: Dark Spruce (`#0C2E28`).
  - Status Klinis Normal: Sage Green (`#4E8752`), Muted Sage (`#EBF2EC`).
  - Status Klinis Risiko (Stunting / Faltering / Danger): Terracotta (`#C85A32`), Muted Terracotta (`#FAECE7`).
- **Border & Card Structure**:
  - Seluruh kartu, container, dan input wajib menggunakan solid stroke 1dp (`#E2E8F0` / `@color/card_border`).
  - Dilarang menggunakan drop shadow buram, efek kartu melayang, gradien ungu-biru murahan, atau glassmorphism berlebihan.
  - Dilarang menggunakan kapsul melayang (floating pills dengan `radius="9999dp"`). Gunakan radius terukur (4dp hingga 8dp).
- **Typography & Metrics**:
  - Seluruh desimal metrik antropometri dan Z-score wajib diformat dengan presisi 2 desimal pasti dan menggunakan alignment `tabular-nums` atau monospace.
  - Kontras teks wajib memenuhi standar WCAG AA (minimal 4.5:1 untuk normal text, 3:1 untuk large text) dan diutamakan WCAG AAA (7:1).
- **Mobile Touch Targets**:
  - Seluruh tombol dan area interaktif mobile wajib memiliki touch target minimal 48x48dp dengan padding fungsional.

---

## 3. Production Security & Backend Architecture
- **PII Encryption**: NIK anak dan data sensitif rekam medis wajib dienkripsi saat transmisi cloud menggunakan AES-128-CBC (`crypto.js`).
- **Rate Limiting Hard Gate**:
  - Rute autentikasi (`/api/v1/auth/login` dan `/login`) wajib dilindungi `authLimiter` (maksimal 3 percobaan per 7 menit).
  - Rute publik dilindungi `apiLimiter` (maksimal 100 request per 15 menit).
- **HTTP Compression & Caching**:
  - Seluruh respons JSON dan HTML > 1 KB wajib dikompresi Gzip Level 9 (`compressionMiddleware.js`).
  - Caching hybrid (`cacheMiddleware.js`) menggunakan Redis dengan fallback otomatis ke Node-Cache.
- **Middleware Discipline**:
  - Dilarang membuat deklarasi ganda untuk middleware `compressionMiddleware`, `cacheMiddleware`, `rateLimiter`, dan `crypto`.

---

## 4. Offline-First Mobile Reliability
- **Single Source of Truth**: Room DB lokal adalah sumber kebenaran data di aplikasi mobile.
- **Reactive Architecture**: Gunakan LiveData atau StateFlow untuk memantau perubahan data antropometri dan antrean sinkronisasi.
- **Idempotent Synchronization**:
  - Pengiriman mutasi batch ke `/api/v1/sync/push` wajib bersifat idempotent. Server memverifikasi duplikasi berdasarkan kombinasi entitas, tanggal, dan NIK.
  - Mutasi lokal yang tertunda disimpan di `antrean_sinkronisasi` dan dieksekusi secara transaksional (ACID).

---

<!-- antislop:start -->
## antislop
For UI, copy, accessibility, mobile layout, or code comments work, read `.agents/skills/antislop/SKILL.md` (core) and then the skill for the task:
- UI / visual: `.agents/skills/antislop-ui/SKILL.md`
- Copy & text: `.agents/skills/antislop-copywriting/SKILL.md`
- Accessibility & people: `.agents/skills/antislop-human/SKILL.md`
- Mobile / responsive: `.agents/skills/antislop-layoutmobile/SKILL.md`
- Code comments: `.agents/skills/antislop-code/SKILL.md`
<!-- antislop:end -->
