# NusaLang (v1.0.0)

**NusaLang** adalah bahasa pemrograman modern berorientasi keamanan dan rekayasa sistem berbasis kata kunci Bahasa Indonesia. Kode sumber NusaLang ditulis dalam berkas `.nusa` menggunakan pembatas `<nusa> ... </nusa>`, lalu dikompilasi menjadi biner terenkripsi polimorfik `.nusx` yang dieksekusi oleh **Nusa Virtual Machine (Nusa-VM)** maupun **Nusa-Embed (JavaScript/Node.js)**.

## Fitur Utama v1.0.0

* **Sintaks Bahasa Indonesia Ekspresif:** Deklarasi `tetap` dan `ubah`, percabangan `jika / lainnya`, perulangan `ulang ... kali`, serta deklarasi `fungsi / balas`.
* **Kompilasi Polimorfik & Terenkripsi (`.nusx`):** Setiap proses `nusa rakit` mengacak tabel instruksi (*opcode*) dan mengenkripsi *bytecode* dengan kunci sesi unik.
* **Zona Isolasi Memori (`@benteng`):** Blok keamanan khusus untuk pengikatan entropi sekali pakai (`::`), aliran kriptografi satu arah (`~>`), dan penghapusan memori RAM (`!~`).
* **Operator Aliran Data (`=>`) & Daftar:** Pemrosesan koleksi data berantai seperti `skor => saring(">=", 80) => urutkan() => cetak`.
* **Pustaka Bawaan Lengkap:** Mendukung manipulasi sistem operasi & berkas, audit keamanan jaringan (`cek_port`, `sandi_sha256`, `acak_token`), hingga *backend* HTTP API Server bawaan (`server_rute`, `server_mulai`).
* **Multi-Runtime:** Tersedia sebagai aplikasi mandiri Windows (`nusa.exe`) dan pustaka *embed* Node.js/JavaScript (`nusa-embed.js`).

## Instalasi Cepat

1. Unduh paket rilis terbaru dari halaman **[GitHub Releases](https://github.com/farrelbastan/nusa-lang/releases)**:
   * **`Nusa-v1.0.0-Windows-x64.zip`** — Aplikasi mandiri Windows (`nusa.exe`) beserta buku panduan dan contoh program.
   * **`nusa-lang-1.0.0.vsix`** — Ekstensi pewarnaan sintaks resmi untuk Visual Studio Code.
2. Ekstrak arsip ZIP, lalu jalankan **`pasang-nusa.bat`** untuk mendaftarkan perintah `nusa` secara otomatis ke sistem.

## Contoh Cepat

Simpan kode berikut sebagai `halo.nusa`:

```html
<nusa>
tetap bahasa = "NusaLang"
ubah nilai = [70, 85, 92, 60, 95]

cetak "Selamat datang di " + bahasa + " v1.0.0!"
nilai => saring(">=", 80) => urutkan() => cetak
</nusa>
```

Rakit dan jalankan melalui terminal:

```bash
nusa rakit halo.nusa
nusa halo.nusx
```

## Struktur Proyek

```text
nusa-lang/
├── core-java/        # Kode sumber Lexer, Parser, AST, Compiler, dan Nusa-VM
├── embed-js/         # Runtime JavaScript/Node.js (nusa-embed.js)
├── vscode-nusa/      # Ekstensi pewarnaan sintaks untuk Visual Studio Code
├── contoh/           # Kumpulan contoh program (.nusa & .nusx)
├── docs/             # Buku panduan lengkap (PANDUAN_NUSA.md)
└── dist/             # Aplikasi mandiri Windows (nusa.exe)
```

## Dokumentasi Lengkap

Baca panduan sintaks lengkap, daftar seluruh fungsi bawaan, dan cara penggunaan `@benteng` di **[docs/PANDUAN_NUSA.md](docs/PANDUAN_NUSA.md)**.

## Catatan

**NusaLang** (`nusa-lang`) merupakan proyek bahasa pemrograman independen yang dikembangkan mulai tahun 2026 dengan fokus pada sintaks Bahasa Indonesia, kompilasi *bytecode* terenkripsi polimorfik, dan keamanan memori. Proyek ini tidak berafiliasi dengan bahasa riset NUSA (*Neat Uniform Simple Architecture*) tahun 2008 karya Bernaridho Imanuel Hutabarat.

## Lisensi

Dirilis di bawah lisensi **[MIT License](LICENSE)** — Copyright (c) 2026 Farrel Bastan Ginting.
