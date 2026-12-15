# Buku Panduan Resmi Bahasa Pemrograman Nusa v1.0.0

## 1. Struktur Dasar Program
Setiap program Nusa wajib menggunakan ekstensi `.nusa` serta diawali tag `<nusa>` dan diakhiri tag `</nusa>`. Komentar satu baris diawali dengan `//`.

```html
<nusa>
// Ini adalah komentar
cetak "Halo, Nusantara!"
</nusa>
```

### Perintah Terminal (CLI)
* `nusa rakit <nama_file.nusa>` — Mengompilasi dan mengenkripsi kode sumber menjadi berkas biner `<nama_file.nusx>`.
* `nusa <nama_file.nusx>` — Menjalankan biner terenkripsi `.nusx` di atas Nusa-VM.
* `nusa ast <nama_file.nusa>` — Menampilkan struktur *Abstract Syntax Tree* (AST) program.

---

## 2. Variabel & Tipe Data
Nusa memisahkan variabel menjadi dua sifat keamanan:
* **`tetap`** — Nilai konstan yang tidak dapat diubah setelah dideklarasikan.
* **`ubah`** — Nilai dinamis yang dapat diperbarui selama program berjalan.

```html
<nusa>
tetap versi = "1.0.0"
ubah skor = 85
ubah aktif = benar
ubah daftar_nilai = [75, 88, 92]

skor = 90
daftar_nilai[0] = 80
</nusa>
```

Tipe data yang didukung: **Teks** (`"..."`), **Angka** (`10`, `3.14`), **Boolean** (`benar`, `salah`), dan **Daftar / Array** (`[...]`).

---

## 3. Operator & Aliran Data (`=>`)
* **Aritmatika:** `+`, `-`, `*`, `/`, `%`
* **Perbandingan:** `==`, `!=`, `>`, `<`, `>=`, `<=`
* **Logika:** `dan`, `atau`
* **Aliran Data (`=>`):** Mengalirkan nilai dari sisi kiri otomatis menjadi argumen pertama ke fungsi di sisi kanan.

```html
<nusa>
tetap angka = [50, 82, 95, 74, 88]
tetap lulus = angka => saring(">=", 80) => petakan("+", 2) => urutkan()
lulus => cetak
</nusa>
```

---

## 4. Percabangan, Perulangan & Fungsi

### Percabangan (`jika` / `lainnya`)
```html
<nusa>
tetap nilai = 85
jika (nilai >= 80) {
    cetak "Predikat: Sangat Baik"
} lainnya jika (nilai >= 70) {
    cetak "Predikat: Baik"
} lainnya {
    cetak "Perlu Perbaikan"
}
</nusa>
```

### Perulangan (`ulang`)
```html
<nusa>
ulang 3 kali {
    cetak "Memindai sistem..."
}

ubah hitung = 1
ulang (hitung <= 3) {
    cetak "Iterasi ke-" + hitung
    hitung = hitung + 1
}
</nusa>
```

### Fungsi (`fungsi` & `balas`)
```html
<nusa>
fungsi hitung_total(harga, diskon) {
    balas harga - diskon
}

cetak hitung_total(150000, 20000)
</nusa>
```

---

## 5. Zona Isolasi Keamanan (`@benteng`)
Blok `@benteng` menyediakan ruang eksekusi terisolasi untuk data kriptografi sensitif:
* `::` (**Ikat Sekali**): Membungkus entropi acak yang otomatis hangus setelah satu kali dibaca.
* `~>` (**Alir Sandi**): Mengalirkan rahasia melalui fungsi *hashing* kriptografi tanpa mengekspos nilai mentahnya ke memori umum.
* `!~` (**Musnah RAM**): Menimpa buffer memori variabel rahasia dengan nol (`0x00`) dan menghapusnya dari RAM.

```html
<nusa>
@benteng(#ACAK_OPCODE) {
    kunci_sesi :: bangkit_acak(256)
    token_akhir ~> kunci_sesi ~> sandi_sha256()
    !~ kunci_sesi
}
</nusa>
```

---

## 6. Referensi Pustaka Bawaan

### A. Modul Daftar & Aliran Data
| Fungsi | Kegunaan | Contoh |
| :--- | :--- | :--- |
| `panjang(x)` | Menghitung jumlah elemen daftar atau panjang teks | `panjang([1, 2, 3])` |
| `tambah(daftar, item)` | Menambahkan elemen baru ke akhir daftar | `tambah(skor, 95)` |
| `hapus(daftar, indeks)` | Menghapus elemen pada indeks tertentu | `hapus(skor, 0)` |
| `gabung_teks(daftar, pemisah)` | Menggabungkan seluruh elemen daftar menjadi teks | `gabung_teks(modul, " -> ")` |
| `saring(daftar, op, nilai)` | Menyaring elemen daftar sesuai kondisi | `saring(skor, ">=", 80)` |
| `petakan(daftar, op, nilai)` | Mengubah setiap elemen daftar dengan operasi | `petakan(skor, "+", 5)` |
| `urutkan(daftar)` | Mengurutkan elemen daftar dari kecil ke besar | `urutkan(skor)` |
| `balikkan(daftar)` | Membalik urutan elemen daftar | `balikkan(modul)` |

### B. Modul Sistem Operasi & Berkas
| Fungsi | Kegunaan | Contoh |
| :--- | :--- | :--- |
| `info_os()` | Mengambil informasi sistem operasi, arsitektur, dan user | `info_os()` |
| `waktu_sekarang()` | Mengambil tanggal dan jam sistem saat ini | `waktu_sekarang()` |
| `baca_berkas(lokasi)` | Membaca isi berkas teks | `baca_berkas("data.txt")` |
| `tulis_berkas(lokasi, isi)` | Menulis atau membuat berkas teks | `tulis_berkas("log.txt", "OK")` |
| `cek_berkas(lokasi)` | Mengecek keberadaan berkas (`benar`/`salah`) | `cek_berkas("log.txt")` |
| `jalankan_perintah(cmd)` | Menjalankan perintah terminal sistem operasi | `jalankan_perintah("whoami")` |

### C. Modul Keamanan Siber & Jaringan
| Fungsi | Kegunaan | Contoh |
| :--- | :--- | :--- |
| `cek_port(host, port)` | Memeriksa apakah port TCP terbuka (`benar`/`salah`) | `cek_port("127.0.0.1", 80)` |
| `sandi_sha256(teks)` | Menghasilkan nilai *hash* SHA-256 (heksadesimal) | `sandi_sha256("rahasia")` |
| `sandi_sha512(teks)` | Menghasilkan nilai *hash* SHA-512 (heksadesimal) | `sandi_sha512("rahasia")` |
| `acak_token(ukuran_byte)` | Membangkitkan token acak kriptografis | `acak_token(32)` |

### D. Modul Backend HTTP Server / API
| Fungsi | Kegunaan | Contoh |
| :--- | :--- | :--- |
| `server_rute(jalur, tipe, respon)` | Mendaftarkan rute HTTP GET beserta tipe kontennya | `server_rute("/api", "application/json", "{}")` |
| `server_mulai(port)` | Menyalakan server HTTP pada port yang ditentukan | `server_mulai(8080)` |

---

## 7. Penggunaan Nusa-Embed (JavaScript / Node.js)
```javascript
const { NusaEmbed } = require("./embed-js/nusa-embed");

async function jalankan() {
    const mesin = new NusaEmbed();
    await mesin.jalankan(`<nusa> cetak "Berjalan di Node.js!" </nusa>`);
}

jalankan();
```