const fs = require("fs");
const os = require("os");
const net = require("net");
const http = require("http");
const crypto = require("crypto");
const { execSync } = require("child_process");

class SinyalBalas {
    constructor(nilai) {
        this.nilai = nilai;
    }
}

class NusaEmbed {
    constructor(opsi = {}) {
        this.onOutput = opsi.onOutput || ((teks) => console.log(`[NUSA-JS] ${teks}`));
        this.memoriGlobal = { variabel: new Map(), tetap: new Set() };
        this.tumpukanBingkai = [this.memoriGlobal];
        this.tabelFungsi = new Map();
        this.brankasBenteng = new Map();
        this.daftarRuteHttp = new Map();
        this.dalamZonaBenteng = false;
    }

    async jalankan(kodeSumber) {
        const tokens = this._pindaiToken(kodeSumber);
        const ast = this._uraiProgram(tokens);

        for (const fn of ast.daftarFungsi) {
            this.tabelFungsi.set(fn.nama, fn);
        }

        const hasilOutput = [];
        const cetakAsli = this.onOutput;
        this.onOutput = (teks) => {
            hasilOutput.push(teks);
            cetakAsli(teks);
        };

        try {
            for (const stmt of ast.daftarPernyataan) {
                await this._eksekusiPernyataan(stmt);
            }
        } finally {
            this.onOutput = cetakAsli;
        }

        return {
            status: "SUKSES",
            versi: "0.4",
            output: hasilOutput
        };
    }

    // =========================================================
    // 1. LEXER (PEMINDAI TOKEN NUSA v0.4)
    // =========================================================
    _pindaiToken(sumber) {
        const daftarToken = [];
        let posisi = 0;
        let baris = 1;

        const intip = (jarak) => (posisi + jarak < sumber.length ? sumber[posisi + jarak] : "\0");
        const bacaKata = () => {
            let hasil = "";
            while (posisi < sumber.length && /[a-zA-Z0-9_]/.test(sumber[posisi])) {
                hasil += sumber[posisi++];
            }
            return hasil;
        };

        while (posisi < sumber.length) {
            const c = sumber[posisi];

            if (c === " " || c === "\r" || c === "\t") {
                posisi++;
            } else if (c === '\n') {
                baris++;
                posisi++;
            } else if (c === "/" && intip(1) === "/") {
                while (posisi < sumber.length && sumber[posisi] !== "\n") {
                    posisi++;
                }
            } else if (c === "<") {
                if (sumber.startsWith("<nusa>", posisi)) {
                    daftarToken.push({ jenis: "TAG_BUKA_NUSA", nilai: "<nusa>", baris });
                    posisi += 6;
                } else if (sumber.startsWith("</nusa>", posisi)) {
                    daftarToken.push({ jenis: "TAG_TUTUP_NUSA", nilai: "</nusa>", baris });
                    posisi += 7;
                } else if (intip(1) === "=") {
                    daftarToken.push({ jenis: "LEBIH_KECIL_SAMA", nilai: "<=", baris });
                    posisi += 2;
                } else {
                    daftarToken.push({ jenis: "LEBIH_KECIL", nilai: "<", baris });
                    posisi++;
                }
            } else if (c === ">" && intip(1) === "=") {
                daftarToken.push({ jenis: "LEBIH_BESAR_SAMA", nilai: ">=", baris });
                posisi += 2;
            } else if (c === "=" && intip(1) === "=") {
                daftarToken.push({ jenis: "SAMA_SAMA", nilai: "==", baris });
                posisi += 2;
            } else if (c === "!" && intip(1) === "=") {
                daftarToken.push({ jenis: "TIDAK_SAMA", nilai: "!=", baris });
                posisi += 2;
            } else if (c === ":" && intip(1) === ":") {
                daftarToken.push({ jenis: "IKAT_SEKALI", nilai: "::", baris });
                posisi += 2;
            } else if (c === "~" && intip(1) === ">") {
                daftarToken.push({ jenis: "ALIR_SANDI", nilai: "~>", baris });
                posisi += 2;
            } else if (c === "!" && intip(1) === "~") {
                daftarToken.push({ jenis: "MUSNAH", nilai: "!~", baris });
                posisi += 2;
            } else if (c === "=" && intip(1) === ">") {
                daftarToken.push({ jenis: "ALIR_DATA", nilai: "=>", baris });
                posisi += 2;
            } else if (c === "@") {
                posisi++;
                const nama = bacaKata();
                if (nama === "benteng") {
                    daftarToken.push({ jenis: "BENTENG", nilai: "@benteng", baris });
                } else {
                    throw new Error(`Error Leksikal [Baris ${baris}]: Anotasi @${nama} tidak dikenal`);
                }
            } else if (c === "#") {
                posisi++;
                daftarToken.push({ jenis: "KAPABILITAS", nilai: "#" + bacaKata(), baris });
            } else if (c === '"') {
                posisi++;
                let teks = "";
                while (posisi < sumber.length && sumber[posisi] !== '"') {
                    const ch = sumber[posisi];
                    if (ch === "\\" && posisi + 1 < sumber.length) {
                        const next = sumber[posisi + 1];
                        const mapEscape = { '"': '"', n: "\n", r: "\r", t: "\t", "\\": "\\" };
                        teks += mapEscape[next] !== undefined ? mapEscape[next] : next;
                        posisi += 2;
                    } else {
                        if (ch === "\n") baris++;
                        teks += ch;
                        posisi++;
                    }
                }
                if (posisi >= sumber.length) {
                    throw new Error(`Error Leksikal [Baris ${baris}]: Tanda kutip teks belum ditutup`);
                }
                posisi++;
                daftarToken.push({ jenis: "TEKS", nilai: teks, baris });
            } else if (/[0-9]/.test(c)) {
                let angka = "";
                while (posisi < sumber.length && /[0-9]/.test(sumber[posisi])) {
                    angka += sumber[posisi++];
                }
                if (posisi < sumber.length && sumber[posisi] === "." && /[0-9]/.test(intip(1))) {
                    angka += sumber[posisi++];
                    while (posisi < sumber.length && /[0-9]/.test(sumber[posisi])) {
                        angka += sumber[posisi++];
                    }
                }
                daftarToken.push({ jenis: "ANGKA", nilai: parseFloat(angka), baris });
            } else if (/[a-zA-Z_]/.test(c)) {
                const kata = bacaKata();
                const kataKunci = {
                    tetap: "TETAP",
                    ubah: "UBAH",
                    cetak: "CETAK",
                    fungsi: "FUNGSI",
                    balas: "BALAS",
                    jika: "JIKA",
                    lainnya: "LAINNYA",
                    ulang: "ULANG",
                    kali: "KALI_KATA",
                    benar: "BENAR",
                    salah: "SALAH",
                    dan: "DAN",
                    atau: "ATAU"
                };
                daftarToken.push({
                    jenis: kataKunci[kata] || "IDENTITAS",
                    nilai: kata,
                    baris
                });
            } else {
                const simbolMap = {
                    "{": "KURUNG_KURAWAL_BUKA",
                    "}": "KURUNG_KURAWAL_TUTUP",
                    "(": "KURUNG_BUKA",
                    ")": "KURUNG_TUTUP",
                    "[": "KURUNG_SIKU_BUKA",
                    "]": "KURUNG_SIKU_TUTUP",
                    ":": "TITIK_DUA",
                    "=": "SAMA_DENGAN",
                    ",": "KOMA",
                    "+": "TAMBAH",
                    "-": "KURANG",
                    "*": "KALI_OP",
                    "/": "BAGI",
                    "%": "MODULO",
                    ">": "LEBIH_BESAR"
                };
                if (!simbolMap[c]) {
                    throw new Error(`Error Leksikal [Baris ${baris}]: Karakter asing '${c}'`);
                }
                daftarToken.push({ jenis: simbolMap[c], nilai: c, baris });
                posisi++;
            }
        }

        daftarToken.push({ jenis: "EOF", nilai: "EOF", baris });
        return daftarToken;
    }

    // =========================================================
    // 2. PARSER (PENYUSUN AST NUSA v0.4)
    // =========================================================
    _uraiProgram(tokens) {
        let indeks = 0;

        const saatIni = () => tokens[indeks];
        const sebelumnya = () => tokens[indeks - 1];
        const selesai = () => saatIni().jenis === "EOF";
        const cek = (jenis) => !selesai() && saatIni().jenis === jenis;
        const maju = () => (!selesai() ? tokens[indeks++] : sebelumnya());
        const cocok = (...jenisList) => {
            for (const j of jenisList) {
                if (cek(j)) {
                    maju();
                    return true;
                }
            }
            return false;
        };
        const wajib = (jenis, pesan) => {
            if (cek(jenis)) return maju();
            throw new Error(`Error Sintaks Nusa [Baris ${saatIni().baris}]: ${pesan}`);
        };

        const uraiBlok = () => {
            wajib("KURUNG_KURAWAL_BUKA", "Diharapkan '{' untuk memulai blok kode");
            const daftar = [];
            while (!cek("KURUNG_KURAWAL_TUTUP") && !selesai()) {
                daftar.push(uraiPernyataan());
            }
            wajib("KURUNG_KURAWAL_TUTUP", "Diharapkan '}' untuk menutup blok kode");
            return daftar;
        };

        const uraiArgumen = () => {
            const args = [];
            if (!cek("KURUNG_TUTUP")) {
                do {
                    args.push(uraiEkspresi());
                } while (cocok("KOMA"));
            }
            wajib("KURUNG_TUTUP", "Diharapkan ')' setelah daftar argumen");
            return args;
        };

        const uraiEkspresi = () => uraiAlirData();

        const uraiAlirData = () => {
            let kiri = uraiLogikaAtau();
            while (cocok("ALIR_DATA")) {
                let namaTujuan;
                if (cocok("CETAK")) {
                    namaTujuan = "cetak";
                } else {
                    namaTujuan = wajib("IDENTITAS", "Diharapkan nama fungsi atau 'cetak' setelah '=>'").nilai;
                }
                const argumenTambahan = cocok("KURUNG_BUKA") ? uraiArgumen() : [];
                kiri = { tipe: "ALIR_DATA", sumber: kiri, namaTujuan, argumenTambahan };
            }
            return kiri;
        };

        const uraiLogikaAtau = () => {
            let kiri = uraiLogikaDan();
            while (cocok("ATAU")) {
                kiri = { tipe: "BINER", op: "atau", kiri, kanan: uraiLogikaDan() };
            }
            return kiri;
        };

        const uraiLogikaDan = () => {
            let kiri = uraiPerbandingan();
            while (cocok("DAN")) {
                kiri = { tipe: "BINER", op: "dan", kiri, kanan: uraiPerbandingan() };
            }
            return kiri;
        };

        const uraiPerbandingan = () => {
            let kiri = uraiPenjumlahan();
            while (cocok("SAMA_SAMA", "TIDAK_SAMA", "LEBIH_BESAR", "LEBIH_KECIL", "LEBIH_BESAR_SAMA", "LEBIH_KECIL_SAMA")) {
                const op = sebelumnya().nilai;
                kiri = { tipe: "BINER", op, kiri, kanan: uraiPenjumlahan() };
            }
            return kiri;
        };

        const uraiPenjumlahan = () => {
            let kiri = uraiPerkalian();
            while (cocok("TAMBAH", "KURANG")) {
                const op = sebelumnya().nilai;
                kiri = { tipe: "BINER", op, kiri, kanan: uraiPerkalian() };
            }
            return kiri;
        };

        const uraiPerkalian = () => {
            let kiri = uraiPostfix();
            while (cocok("KALI_OP", "BAGI", "MODULO")) {
                const op = sebelumnya().nilai;
                kiri = { tipe: "BINER", op, kiri, kanan: uraiPostfix() };
            }
            return kiri;
        };

        const uraiPostfix = () => {
            let expr = uraiPrimer();
            while (cocok("KURUNG_SIKU_BUKA")) {
                const indeks = uraiEkspresi();
                wajib("KURUNG_SIKU_TUTUP", "Diharapkan ']' setelah indeks daftar");
                expr = { tipe: "AKSES_INDEKS", target: expr, indeks };
            }
            return expr;
        };

        const uraiPrimer = () => {
            if (cocok("KURUNG_SIKU_BUKA")) {
                const elemen = [];
                if (!cek("KURUNG_SIKU_TUTUP")) {
                    do {
                        elemen.push(uraiEkspresi());
                    } while (cocok("KOMA"));
                }
                wajib("KURUNG_SIKU_TUTUP", "Diharapkan ']' untuk menutup daftar");
                return { tipe: "DAFTAR", elemen };
            }
            if (cocok("KURANG")) {
                return { tipe: "BINER", op: "-", kiri: { tipe: "LITERAL", nilai: 0 }, kanan: uraiPostfix() };
            }
            if (cocok("ANGKA", "TEKS")) {
                return { tipe: "LITERAL", nilai: sebelumnya().nilai };
            }
            if (cocok("BENAR")) return { tipe: "LITERAL", nilai: true };
            if (cocok("SALAH")) return { tipe: "LITERAL", nilai: false };
            if (cocok("KURUNG_BUKA")) {
                const dalam = uraiEkspresi();
                wajib("KURUNG_TUTUP", "Diharapkan ')' untuk menutup ekspresi");
                return dalam;
            }
            if (cocok("IDENTITAS")) {
                const nama = sebelumnya().nilai;
                if (cocok("KURUNG_BUKA")) {
                    return { tipe: "PANGGIL_FUNGSI", nama, argumen: uraiArgumen() };
                }
                return { tipe: "VARIABEL", nama };
            }
            throw new Error(`Error Sintaks Nusa [Baris ${saatIni().baris}]: Ekspresi tidak valid '${saatIni().nilai}'`);
        };

        const uraiEkspresiBenteng = () => {
            if (cocok("TEKS")) return `"${sebelumnya().nilai}"`;
            if (cocok("ANGKA")) return String(sebelumnya().nilai);
            if (cocok("IDENTITAS")) {
                const nama = sebelumnya().nilai;
                if (cocok("KURUNG_BUKA")) {
                    let arg = "";
                    while (!cek("KURUNG_TUTUP") && !selesai()) {
                        arg += maju().nilai;
                    }
                    wajib("KURUNG_TUTUP", "Diharapkan ')' pada fungsi sandi");
                    return `${nama}(${arg})`;
                }
                return nama;
            }
            throw new Error(`Error Keamanan Nusa [Baris ${saatIni().baris}]: Ekspresi sandi tidak valid`);
        };

        const uraiPernyataanBenteng = () => {
            if (cocok("MUSNAH")) {
                const target = wajib("IDENTITAS", "Diharapkan nama variabel setelah '!~'");
                return { tipe: "MUSNAH_RAM", variabel: target.nilai };
            }
            if (cek("IDENTITAS")) {
                const nama = maju().nilai;
                if (cocok("IKAT_SEKALI")) {
                    return { tipe: "IKAT_SEKALI", variabel: nama, sumber: uraiEkspresiBenteng() };
                }
                if (cocok("ALIR_SANDI")) {
                    const jalur = [uraiEkspresiBenteng()];
                    while (cocok("ALIR_SANDI")) {
                        jalur.push(uraiEkspresiBenteng());
                    }
                    return { tipe: "ALIR_SANDI", target: nama, jalur };
                }
            }
            throw new Error(`Error Keamanan Nusa [Baris ${saatIni().baris}]: Instruksi tidak sah di dalam blok @benteng`);
        };

        const uraiFungsi = () => {
            wajib("FUNGSI", "Diharapkan kata kunci 'fungsi'");
            const nama = wajib("IDENTITAS", "Diharapkan nama fungsi").nilai;
            wajib("KURUNG_BUKA", "Diharapkan '(' setelah nama fungsi");
            const parameter = [];
            if (!cek("KURUNG_TUTUP")) {
                do {
                    parameter.push(wajib("IDENTITAS", "Diharapkan nama parameter").nilai);
                } while (cocok("KOMA"));
            }
            wajib("KURUNG_TUTUP", "Diharapkan ')' setelah parameter");
            return { tipe: "FUNGSI", nama, parameter, blok: uraiBlok() };
        };

        const uraiPernyataan = () => {
            if (cocok("TETAP", "UBAH")) {
                const sifat = sebelumnya().nilai;
                const nama = wajib("IDENTITAS", `Diharapkan nama variabel setelah '${sifat}'`).nilai;
                wajib("SAMA_DENGAN", "Diharapkan '=' setelah nama variabel");
                return { tipe: "DEKLARASI", sifat, nama, nilai: uraiEkspresi() };
            }

            if (cocok("JIKA")) {
                wajib("KURUNG_BUKA", "Diharapkan '(' setelah 'jika'");
                const kondisi = uraiEkspresi();
                wajib("KURUNG_TUTUP", "Diharapkan ')' setelah kondisi 'jika'");
                const blokJika = uraiBlok();
                let blokLainnya = null;
                if (cocok("LAINNYA")) {
                    blokLainnya = cek("JIKA") ? [uraiPernyataan()] : uraiBlok();
                }
                return { tipe: "JIKA", kondisi, blokJika, blokLainnya };
            }

            if (cocok("ULANG")) {
                if (cocok("KURUNG_BUKA")) {
                    const kondisi = uraiEkspresi();
                    wajib("KURUNG_TUTUP", "Diharapkan ')' setelah kondisi 'ulang'");
                    return { tipe: "ULANG_KONDISI", kondisi, blok: uraiBlok() };
                } else {
                    const jumlah = uraiEkspresi();
                    wajib("KALI_KATA", "Diharapkan kata kunci 'kali' (contoh: ulang 5 kali)");
                    return { tipe: "ULANG_KALI", jumlah, blok: uraiBlok() };
                }
            }

            if (cocok("BALAS")) {
                if (cek("KURUNG_KURAWAL_TUTUP") || cek("TAG_TUTUP_NUSA")) {
                    return { tipe: "BALAS", nilai: null };
                }
                return { tipe: "BALAS", nilai: uraiEkspresi() };
            }

            if (cocok("CETAK")) {
                return { tipe: "CETAK", ekspresi: uraiEkspresi() };
            }

            if (cocok("BENTENG")) {
                wajib("KURUNG_BUKA", "Diharapkan '(' setelah @benteng");
                let cfg = "";
                while (!cek("KURUNG_TUTUP") && !selesai()) {
                    cfg += maju().nilai + " ";
                }
                wajib("KURUNG_TUTUP", "Diharapkan ')' setelah konfigurasi @benteng");
                wajib("KURUNG_KURAWAL_BUKA", "Diharapkan '{' untuk memulai blok @benteng");
                const isi = [];
                while (!cek("KURUNG_KURAWAL_TUTUP") && !selesai()) {
                    isi.push(uraiPernyataanBenteng());
                }
                wajib("KURUNG_KURAWAL_TUTUP", "Diharapkan '}' untuk menutup blok @benteng");
                return { tipe: "BENTENG", konfigurasi: cfg.trim(), isi };
            }

            if (cek("IDENTITAS") && tokens[indeks + 1] && tokens[indeks + 1].jenis === "SAMA_DENGAN") {
                const ident = maju();
                maju();
                return { tipe: "UBAH_NILAI", nama: ident.nilai, nilai: uraiEkspresi() };
            }

            const barisAwal = saatIni().baris;
            const expr = uraiEkspresi();
            if (expr.tipe === "AKSES_INDEKS" && expr.target.tipe === "VARIABEL" && cocok("SAMA_DENGAN")) {
                return { tipe: "UBAH_INDEKS", nama: expr.target.nama, indeks: expr.indeks, nilai: uraiEkspresi() };
            }
            if (expr.tipe === "PANGGIL_FUNGSI" || expr.tipe === "ALIR_DATA") {
                return { tipe: "EKSPRESI_STMT", ekspresi: expr };
            }

            throw new Error(`Error Sintaks Nusa [Baris ${barisAwal}]: Pernyataan tidak valid`);
        };

        if (!cocok("TAG_BUKA_NUSA")) {
            throw new Error(`Error Sintaks Nusa [Baris ${saatIni().baris}]: Kode wajib diawali dengan tag <nusa>`);
        }

        const daftarFungsi = [];
        const daftarPernyataan = [];
        while (!cek("TAG_TUTUP_NUSA") && !selesai()) {
            if (cek("FUNGSI")) {
                daftarFungsi.push(uraiFungsi());
            } else {
                daftarPernyataan.push(uraiPernyataan());
            }
        }

        if (!cocok("TAG_TUTUP_NUSA")) {
            throw new Error(`Error Sintaks Nusa [Baris ${saatIni().baris}]: Kode wajib ditutup dengan tag </nusa>`);
        }

        return { daftarFungsi, daftarPernyataan };
    }

    // =========================================================
    // 3. RUNTIME EKSEKUSI NUSA v0.4 (DAFTAR, ALIRAN, OS, CYBER & API)
    // =========================================================
    async _eksekusiBlok(daftarStmt) {
        this.tumpukanBingkai.push({ variabel: new Map(), tetap: new Set() });
        try {
            for (const stmt of daftarStmt) {
                await this._eksekusiPernyataan(stmt);
            }
        } finally {
            this.tumpukanBingkai.pop();
        }
    }

    async _eksekusiPernyataan(node) {
        switch (node.tipe) {
            case "DEKLARASI": {
                const aktif = this.tumpukanBingkai[this.tumpukanBingkai.length - 1];
                if (aktif.tetap.has(node.nama)) {
                    throw new Error(`Error Nusa-JS: Variabel tetap '${node.nama}' tidak boleh dideklarasikan ulang!`);
                }
                const val = await this._evaluasiEkspresi(node.nilai);
                aktif.variabel.set(node.nama, val);
                if (node.sifat === "tetap") aktif.tetap.add(node.nama);
                break;
            }
            case "UBAH_NILAI": {
                const val = await this._evaluasiEkspresi(node.nilai);
                this._perbaruiVariabel(node.nama, val);
                break;
            }
            case "UBAH_INDEKS": {
                const idx = this._keAngka(await this._evaluasiEkspresi(node.indeks), "indeks");
                const val = await this._evaluasiEkspresi(node.nilai);
                this._perbaruiElemenDaftar(node.nama, idx, val);
                break;
            }
            case "CETAK": {
                const val = await this._evaluasiEkspresi(node.ekspresi);
                this.onOutput(this._formatTeks(val));
                break;
            }
            case "JIKA": {
                const kondisi = await this._evaluasiEkspresi(node.kondisi);
                if (this._keBoolean(kondisi)) {
                    await this._eksekusiBlok(node.blokJika);
                } else if (node.blokLainnya) {
                    await this._eksekusiBlok(node.blokLainnya);
                }
                break;
            }
            case "ULANG_KONDISI": {
                while (this._keBoolean(await this._evaluasiEkspresi(node.kondisi))) {
                    await this._eksekusiBlok(node.blok);
                }
                break;
            }
            case "ULANG_KALI": {
                const batas = this._keAngka(await this._evaluasiEkspresi(node.jumlah), "ulang");
                for (let i = 0; i < batas; i++) {
                    await this._eksekusiBlok(node.blok);
                }
                break;
            }
            case "BALAS": {
                const val = node.nilai ? await this._evaluasiEkspresi(node.nilai) : "";
                throw new SinyalBalas(val);
            }
            case "EKSPRESI_STMT": {
                await this._evaluasiEkspresi(node.ekspresi);
                break;
            }
            case "BENTENG": {
                this.dalamZonaBenteng = true;
                this.onOutput(`[BENTENG-JS] Mengaktifkan isolasi memori (${node.konfigurasi})`);
                for (const item of node.isi) {
                    this._eksekusiBenteng(item);
                }
                this.dalamZonaBenteng = false;
                this.onOutput("[BENTENG-JS] Isolasi memori ditutup dengan aman.");
                break;
            }
        }
    }

    _eksekusiBenteng(node) {
        if (!this.dalamZonaBenteng) {
            throw new Error("Pelanggaran Keamanan: Instruksi sandi ilegal di luar blok @benteng!");
        }

        if (node.tipe === "IKAT_SEKALI") {
            const entropi = crypto.randomBytes(32);
            this.brankasBenteng.set(node.variabel, {
                buffer: entropi,
                sekaliPakai: true,
                sudahDibaca: false
            });
            this.onOutput(`[BENTENG-JS] '${node.variabel}' diikat via '${node.sumber}' (Mode: SEKALI-PAKAI)`);
        } else if (node.tipe === "ALIR_SANDI") {
            const hash = crypto.createHash("sha256");
            for (const langkah of node.jalur) {
                for (const [kunciVar, item] of this.brankasBenteng.entries()) {
                    if (langkah.includes(kunciVar)) {
                        if (item.sekaliPakai && item.sudahDibaca) {
                            throw new Error(`PELANGGARAN KEAMANAN: Variabel sekali-pakai '${kunciVar}' sudah hangus!`);
                        }
                        item.sudahDibaca = true;
                        hash.update(item.buffer);
                    }
                }
                hash.update(langkah);
            }
            const hasilSegel = hash.digest();
            this.brankasBenteng.set(node.target, {
                buffer: hasilSegel,
                sekaliPakai: false,
                sudahDibaca: false
            });
            this.onOutput(`[BENTENG-JS] Aliran sandi (~>) menyegel '${node.target}' -> ${hasilSegel.toString("hex").slice(0, 16)}... (256-bit)`);
        } else if (node.tipe === "MUSNAH_RAM") {
            const item = this.brankasBenteng.get(node.variabel);
            if (item && item.buffer) {
                item.buffer.fill(0);
            }
            this.brankasBenteng.delete(node.variabel);
            this.onOutput(`[BENTENG-JS] Memori '${node.variabel}' dimusnahkan dari RAM (!~)`);
        }
    }

    async _evaluasiEkspresi(expr) {
        if (expr.tipe === "LITERAL") return expr.nilai;
        if (expr.tipe === "VARIABEL") return this._ambilVariabel(expr.nama);
        if (expr.tipe === "DAFTAR") {
            const arr = [];
            for (const el of expr.elemen) arr.push(await this._evaluasiEkspresi(el));
            return arr;
        }
        if (expr.tipe === "AKSES_INDEKS") {
            const daftar = await this._evaluasiEkspresi(expr.target);
            const idx = this._keAngka(await this._evaluasiEkspresi(expr.indeks), "indeks");
            if (!Array.isArray(daftar)) {
                throw new Error(`Error Nusa-JS: Operasi indeks hanya berlaku untuk daftar, bukan '${this._formatTeks(daftar)}'`);
            }
            if (idx < 0 || idx >= daftar.length) {
                throw new Error(`Error Nusa-JS: Indeks ${idx} di luar batas daftar (ukuran: ${daftar.length})`);
            }
            return daftar[idx];
        }
        if (expr.tipe === "ALIR_DATA") {
            const nilaiKiri = await this._evaluasiEkspresi(expr.sumber);
            const target = expr.namaTujuan === "cetak" ? "_alir_cetak" : expr.namaTujuan;
            return await this._panggilFungsi(target, [{ tipe: "LITERAL", nilai: nilaiKiri }, ...expr.argumenTambahan]);
        }
        if (expr.tipe === "PANGGIL_FUNGSI") return await this._panggilFungsi(expr.nama, expr.argumen);
        if (expr.tipe === "BINER") {
            const kiri = await this._evaluasiEkspresi(expr.kiri);
            const kanan = await this._evaluasiEkspresi(expr.kanan);
            return this._hitungOperasi(kiri, expr.op, kanan);
        }
        throw new Error("Error Nusa-JS: Ekspresi tidak dikenali");
    }

    async _panggilFungsi(nama, argumenNode) {
        const args = [];
        for (const a of argumenNode) {
            args.push(await this._evaluasiEkspresi(a));
        }

        if (this._adalahFungsiBawaan(nama)) {
            return await this._eksekusiFungsiBawaan(nama, args);
        }

        const fn = this.tabelFungsi.get(nama);
        if (!fn) {
            throw new Error(`Error Nusa-JS: Fungsi '${nama}' tidak ditemukan!`);
        }
        if (fn.parameter.length !== args.length) {
            throw new Error(`Error Nusa-JS: Fungsi '${nama}' butuh ${fn.parameter.length} argumen, diterima ${args.length}`);
        }

        const bingkaiLokal = { variabel: new Map(), tetap: new Set() };
        for (let i = 0; i < args.length; i++) {
            bingkaiLokal.variabel.set(fn.parameter[i], args[i]);
        }

        this.tumpukanBingkai.push(bingkaiLokal);
        try {
            for (const stmt of fn.blok) {
                await this._eksekusiPernyataan(stmt);
            }
            return "";
        } catch (err) {
            if (err instanceof SinyalBalas) {
                return err.nilai;
            }
            throw err;
        } finally {
            this.tumpukanBingkai.pop();
        }
    }

    // =========================================================
    // 4. PUSTAKA BAWAAN NUSA v0.4
    // =========================================================
    _adalahFungsiBawaan(nama) {
        return [
            "_alir_cetak", "panjang", "tambah", "hapus", "gabung_teks",
            "saring", "petakan", "urutkan", "balikkan",
            "info_os", "waktu_sekarang", "baca_berkas", "tulis_berkas", "cek_berkas",
            "jalankan_perintah", "cek_port", "sandi_sha256", "sandi_sha512",
            "acak_token", "server_rute", "server_mulai"
        ].includes(nama);
    }

    async _eksekusiFungsiBawaan(nama, args) {
        const wajibArg = (jml) => {
            if (args.length !== jml) {
                throw new Error(`Error Nusa-JS: Fungsi '${nama}' membutuhkan ${jml} argumen, diterima ${args.length}`);
            }
        };
        const wajibDaftar = (obj) => {
            if (!Array.isArray(obj)) {
                throw new Error(`Error Nusa-JS: Operasi '${nama}' hanya berlaku untuk daftar, bukan '${this._formatTeks(obj)}'`);
            }
            return obj;
        };

        switch (nama) {
            // --- MODUL DAFTAR & ALIRAN DATA (=>) ---
            case "_alir_cetak": {
                if (args.length !== 1) throw new Error("Error Nusa-JS: Fungsi 'cetak' membutuhkan 1 argumen");
                this.onOutput(this._formatTeks(args[0]));
                return args[0];
            }
            case "panjang": {
                wajibArg(1);
                if (Array.isArray(args[0]) || typeof args[0] === "string") return args[0].length;
                throw new Error("Error Nusa-JS: Fungsi 'panjang' hanya berlaku untuk daftar atau teks!");
            }
            case "tambah": {
                wajibArg(2);
                const daftar = wajibDaftar(args[0]);
                daftar.push(args[1]);
                return daftar;
            }
            case "hapus": {
                wajibArg(2);
                const daftar = wajibDaftar(args[0]);
                const idx = this._keAngka(args[1], nama);
                if (idx < 0 || idx >= daftar.length) {
                    throw new Error(`Error Nusa-JS: Indeks ${idx} di luar batas daftar!`);
                }
                daftar.splice(idx, 1);
                return daftar;
            }
            case "gabung_teks": {
                wajibArg(2);
                const daftar = wajibDaftar(args[0]);
                const pemisah = this._formatTeks(args[1]);
                return daftar.map((item) => this._formatTeks(item)).join(pemisah);
            }
            case "saring": {
                wajibArg(3);
                const daftar = wajibDaftar(args[0]);
                const op = this._formatTeks(args[1]);
                const pembanding = args[2];
                return daftar.filter((item) => this._keBoolean(this._hitungOperasi(item, op, pembanding)));
            }
            case "petakan": {
                wajibArg(3);
                const daftar = wajibDaftar(args[0]);
                const op = this._formatTeks(args[1]);
                const nilai = args[2];
                return daftar.map((item) => this._hitungOperasi(item, op, nilai));
            }
            case "urutkan": {
                wajibArg(1);
                const salinan = [...wajibDaftar(args[0])];
                salinan.sort((a, b) => {
                    if (typeof a === "number" && typeof b === "number") return a - b;
                    return this._formatTeks(a).localeCompare(this._formatTeks(b));
                });
                return salinan;
            }
            case "balikkan": {
                wajibArg(1);
                return [...wajibDaftar(args[0])].reverse();
            }

            // --- MODUL SISTEM OPERASI & BERKAS ---
            case "info_os": {
                wajibArg(0);
                return `${os.type()} (${os.arch()}) | User: ${os.userInfo().username}`;
            }
            case "waktu_sekarang": {
                wajibArg(0);
                const d = new Date();
                const pad = (n) => String(n).padStart(2, "0");
                return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
            }
            case "baca_berkas": {
                wajibArg(1);
                const lokasi = this._formatTeks(args[0]);
                if (!fs.existsSync(lokasi)) {
                    throw new Error(`Error Nusa-OS: Berkas '${lokasi}' tidak ditemukan!`);
                }
                return fs.readFileSync(lokasi, "utf8");
            }
            case "tulis_berkas": {
                wajibArg(2);
                fs.writeFileSync(this._formatTeks(args[0]), this._formatTeks(args[1]), "utf8");
                return true;
            }
            case "cek_berkas": {
                wajibArg(1);
                return fs.existsSync(this._formatTeks(args[0]));
            }
            case "jalankan_perintah": {
                wajibArg(1);
                return execSync(this._formatTeks(args[0]), { encoding: "utf8" }).trim();
            }

            // --- MODUL CYBERSECURITY & JARINGAN ---
            case "cek_port": {
                wajibArg(2);
                const host = this._formatTeks(args[0]);
                const port = this._keAngka(args[1], nama);
                return await new Promise((resolve) => {
                    const soket = new net.Socket();
                    soket.setTimeout(250);
                    soket.once("connect", () => { soket.destroy(); resolve(true); });
                    soket.once("timeout", () => { soket.destroy(); resolve(false); });
                    soket.once("error", () => { soket.destroy(); resolve(false); });
                    soket.connect(port, host);
                });
            }
            case "sandi_sha256": {
                wajibArg(1);
                return crypto.createHash("sha256").update(this._formatTeks(args[0])).digest("hex");
            }
            case "sandi_sha512": {
                wajibArg(1);
                return crypto.createHash("sha512").update(this._formatTeks(args[0])).digest("hex");
            }
            case "acak_token": {
                wajibArg(1);
                const ukuran = this._keAngka(args[0], nama);
                if (ukuran <= 0 || ukuran > 1024) {
                    throw new Error("Error Nusa-Cyber: Ukuran token harus antara 1 hingga 1024 byte!");
                }
                return crypto.randomBytes(ukuran).toString("hex");
            }

            // --- MODUL BACKEND HTTP SERVER / API ---
            case "server_rute": {
                wajibArg(3);
                const jalur = this._formatTeks(args[0]);
                const tipeKonten = this._formatTeks(args[1]);
                const isiRespon = this._formatTeks(args[2]);
                this.daftarRuteHttp.set(jalur, { tipeKonten, isiRespon });
                this.onOutput(`[NUSA-SERVER-JS] Rute terdaftar -> ${jalur} (${tipeKonten})`);
                return true;
            }
            case "server_mulai": {
                if (args.length !== 1 && args.length !== 3) {
                    throw new Error("Error Nusa-Server: 'server_mulai' butuh 1 atau 3 argumen");
                }
                const port = this._keAngka(args[0], nama);
                if (args.length === 3) {
                    this.daftarRuteHttp.set(this._formatTeks(args[1]), {
                        tipeKonten: "application/json",
                        isiRespon: this._formatTeks(args[2])
                    });
                }
                if (!this.daftarRuteHttp.has("/")) {
                    this.daftarRuteHttp.set("/", {
                        tipeKonten: "application/json",
                        isiRespon: JSON.stringify({ bahasa: "Nusa-JS", versi: "0.4", status: "aktif" })
                    });
                }

                const server = http.createServer((req, res) => {
                    const jalurReq = (req.url || "/").split("?")[0];
                    const klien = req.socket.remoteAddress || "unknown";
                    this.onOutput(`[NUSA-API-JS] ${req.method} ${req.url} <- ${klien}`);

                    const rute = this.daftarRuteHttp.get(jalurReq);
                    if (rute) {
                        res.writeHead(200, {
                            "Content-Type": `${rute.tipeKonten}; charset=utf-8`,
                            "X-Powered-By": "Nusa-Embed-JS/0.4"
                        });
                        res.end(rute.isiRespon);
                    } else {
                        res.writeHead(404, { "Content-Type": "application/json; charset=utf-8" });
                        res.end(JSON.stringify({ error: "Rute tidak ditemukan", jalur: jalurReq }));
                    }
                });

                await new Promise((resolve) => server.listen(port, resolve));
                this.onOutput("====================================================");
                this.onOutput(` [NUSA-SERVER-JS v0.4] Aktif di http://localhost:${port}`);
                this.onOutput(" Tekan Ctrl + C di terminal untuk menghentikan server");
                this.onOutput("====================================================");
                return true;
            }
        }
    }

    // =========================================================
    // 5. UTILITAS MEMORI & OPERATOR
    // =========================================================
    _ambilVariabel(nama) {
        for (let i = this.tumpukanBingkai.length - 1; i >= 0; i--) {
            if (this.tumpukanBingkai[i].variabel.has(nama)) {
                return this.tumpukanBingkai[i].variabel.get(nama);
            }
        }
        throw new Error(`Error Nusa-JS: Variabel '${nama}' belum dideklarasikan!`);
    }

    _perbaruiVariabel(nama, nilaiBaru) {
        for (let i = this.tumpukanBingkai.length - 1; i >= 0; i--) {
            const bingkai = this.tumpukanBingkai[i];
            if (bingkai.variabel.has(nama)) {
                if (bingkai.tetap.has(nama)) {
                    throw new Error(`Error Nusa-JS: Variabel tetap '${nama}' tidak boleh diubah nilainya!`);
                }
                bingkai.variabel.set(nama, nilaiBaru);
                return;
            }
        }
        throw new Error(`Error Nusa-JS: Variabel '${nama}' belum dideklarasikan!`);
    }

    _perbaruiElemenDaftar(nama, idx, nilaiBaru) {
        for (let i = this.tumpukanBingkai.length - 1; i >= 0; i--) {
            const bingkai = this.tumpukanBingkai[i];
            if (bingkai.variabel.has(nama)) {
                if (bingkai.tetap.has(nama)) {
                    throw new Error(`Error Nusa-JS: Daftar tetap '${nama}' tidak boleh diubah elemennya!`);
                }
                const daftar = bingkai.variabel.get(nama);
                if (!Array.isArray(daftar)) {
                    throw new Error(`Error Nusa-JS: Variabel '${nama}' bukan sebuah daftar!`);
                }
                if (idx < 0 || idx >= daftar.length) {
                    throw new Error(`Error Nusa-JS: Indeks ${idx} di luar batas daftar '${nama}'!`);
                }
                daftar[idx] = nilaiBaru;
                return;
            }
        }
        throw new Error(`Error Nusa-JS: Variabel '${nama}' belum dideklarasikan!`);
    }

    _hitungOperasi(kiri, op, kanan) {
        if (op === "+" && (typeof kiri === "string" || typeof kanan === "string")) {
            return this._formatTeks(kiri) + this._formatTeks(kanan);
        }
        if (op === "==") return this._formatTeks(kiri) === this._formatTeks(kanan);
        if (op === "!=") return this._formatTeks(kiri) !== this._formatTeks(kanan);
        if (op === "dan") return this._keBoolean(kiri) && this._keBoolean(kanan);
        if (op === "atau") return this._keBoolean(kiri) || this._keBoolean(kanan);

        const a = this._keAngka(kiri, op);
        const b = this._keAngka(kanan, op);
        switch (op) {
            case "+": return a + b;
            case "-": return a - b;
            case "*": return a * b;
            case "/":
                if (b === 0) throw new Error("Error Nusa-JS: Pembagian dengan nol tidak diizinkan!");
                return a / b;
            case "%": return a % b;
            case ">": return a > b;
            case "<": return a < b;
            case ">=": return a >= b;
            case "<=": return a <= b;
            default: throw new Error(`Error Nusa-JS: Operator tidak dikenal '${op}'`);
        }
    }

    _keAngka(obj, op) {
        if (typeof obj === "number" && !Number.isNaN(obj)) return obj;
        throw new Error(`Error Nusa-JS: Operator/fungsi '${op}' membutuhkan angka, bukan '${this._formatTeks(obj)}'`);
    }

    _keBoolean(obj) {
        if (typeof obj === "boolean") return obj;
        if (typeof obj === "number") return obj !== 0;
        if (typeof obj === "string") return obj.length > 0;
        if (Array.isArray(obj)) return obj.length > 0;
        return false;
    }

    _formatTeks(obj) {
        if (obj === null || obj === undefined) return "";
        if (typeof obj === "boolean") return obj ? "benar" : "salah";
        if (Array.isArray(obj)) return "[" + obj.map((x) => this._formatTeks(x)).join(", ") + "]";
        return String(obj);
    }
}

module.exports = { NusaEmbed };
