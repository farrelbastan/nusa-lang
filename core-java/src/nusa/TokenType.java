package nusa;

public enum TokenType {
    // Tag Struktur Utama
    TAG_BUKA_NUSA,      // <nusa>
    TAG_TUTUP_NUSA,     // </nusa>

    // Kata Kunci Zona Terbuka
    TETAP,              // tetap
    UBAH,               // ubah
    CETAK,              // cetak
    FUNGSI,             // fungsi
    BALAS,              // balas
    JIKA,               // jika
    LAINNYA,            // lainnya
    ULANG,              // ulang
    KALI_KATA,          // kali
    BENAR,              // benar
    SALAH,              // salah
    DAN,                // dan
    ATAU,               // atau

    // Kata Kunci & Simbol Zona Benteng (Keamanan)
    BENTENG,            // @benteng
    IKAT_SEKALI,        // ::
    ALIR_SANDI,         // ~>
    MUSNAH,             // !~
    ALIR_DATA,          // =>
    KAPABILITAS,        // #ACAK_OPCODE, dll

    // Tipe Data & Simbol Umum
    IDENTITAS,          // nama variabel/fungsi
    TEKS,               // "string"
    ANGKA,              // 123 atau 3.14
    KURUNG_KURAWAL_BUKA,  // {
    KURUNG_KURAWAL_TUTUP, // }
    KURUNG_BUKA,        // (
    KURUNG_TUTUP,       // )
    KURUNG_SIKU_BUKA,   // [
    KURUNG_SIKU_TUTUP,  // ]
    TITIK_DUA,          // :
    SAMA_DENGAN,        // =
    KOMA,               // ,

    // Operator Matematika & Perbandingan
    TAMBAH,             // +
    KURANG,             // -
    KALI_OP,            // *
    BAGI,               // /
    MODULO,             // %
    SAMA_SAMA,          // ==
    TIDAK_SAMA,         // !=
    LEBIH_BESAR,        // >
    LEBIH_KECIL,        // <
    LEBIH_BESAR_SAMA,   // >=
    LEBIH_KECIL_SAMA,   // <=

    EOF
}
