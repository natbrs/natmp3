import { build } from "esbuild";
import { readFile, readdir, writeFile } from "node:fs/promises";
import path from "node:path";

const outputDirectory = path.resolve("../../src/main/resources/x-transaction");
const result = await build({
  entryPoints: ["generate.mjs"],
  bundle: true,
  format: "esm",
  platform: "node",
  target: "es2022",
  legalComments: "none",
  metafile: true,
  outfile: path.join(outputDirectory, "generate.mjs"),
});

const packages = new Set();
for (const input of Object.keys(result.metafile.inputs)) {
  const match = input.replaceAll("\\", "/").match(/(?:^|\/)node_modules\/((?:@[^/]+\/)?[^/]+)/);
  if (match) packages.add(match[1]);
}
const notices = [];
for (const name of [...packages].sort()) {
  const directory = path.join("node_modules", name);
  const metadata = JSON.parse(await readFile(path.join(directory, "package.json"), "utf8"));
  const licenseFiles = (await readdir(directory)).filter((file) => /^(license|copying|notice)(\.|$)/i.test(file));
  if (!licenseFiles.length) throw new Error(`Missing license file for ${name}`);
  for (const file of licenseFiles.sort()) {
    notices.push(`${name}@${metadata.version} (${file})\n\n${await readFile(path.join(directory, file), "utf8")}`);
  }
}
await writeFile(path.join(outputDirectory, "THIRD-PARTY-NOTICES.txt"), notices.join("\n\n---\n\n"));