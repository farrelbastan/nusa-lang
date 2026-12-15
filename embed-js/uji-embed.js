const fs = require("fs");
const { NusaEmbed } = require("./nusa-embed");

async function main() {
    const targetFile = process.argv[2] || "../contoh/fitur_v2.nusa";
    const kodeNusa = fs.readFileSync(targetFile, "utf8");

    const mesinNusa = new NusaEmbed();
    await mesinNusa.jalankan(kodeNusa);
}

main().catch((err) => {
    console.error(`\n[NUSA-JS ERROR] ${err.message}`);
    process.exit(1);
});
