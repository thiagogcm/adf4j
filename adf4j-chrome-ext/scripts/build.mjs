#!/usr/bin/env node
// Assembles the unpacked extension in dist, and zips it for the Chrome Web Store.
import { execFileSync } from 'node:child_process';
import { access, cp, readFile, readdir, rm } from 'node:fs/promises';
import { resolve } from 'node:path';

const project = resolve(import.meta.dirname, '..');
const repository = resolve(project, '..');
const wasmPackage = resolve(repository, 'dist/npm/adf4j-wasm');
const output = resolve(project, 'dist');
const zip = resolve(project, 'adf4j-copy-as-markdown.zip');

await access(wasmPackage).catch(() => {
  throw new Error(`Missing ${wasmPackage}. Run \`just wasm-npm\` first, or \`just chrome-ext\`.`);
});
await rm(output, { force: true, recursive: true });
await rm(zip, { force: true });

await cp(resolve(project, 'src'), output, { recursive: true });
await cp(resolve(project, 'assets'), output, { recursive: true });
await cp(resolve(project, 'manifest.json'), resolve(output, 'manifest.json'));
await cp(resolve(repository, 'LICENSE'), resolve(output, 'LICENSE'));
for (const file of ['adf4j-wasm.mjs', 'adf4j-wasm.js', 'adf4j-wasm.js.wasm']) {
  await cp(resolve(wasmPackage, file), resolve(output, file));
}

// The Web Store rejects code that the package does not contain.
const remoteScript =
  /\b(?:importScripts|import)\s*\(\s*['"]https?:\/\/|(?:script|worker)\.src\s*=\s*['"]https?:\/\//i;
for (const file of await readdir(output)) {
  if (/\.m?js$/.test(file) && remoteScript.test(await readFile(resolve(output, file), 'utf8'))) {
    throw new Error(`Remote script reference found in package file: ${file}`);
  }
}

// -X leaves out file attributes, and -D leaves out directory entries.
execFileSync('zip', ['-X', '-D', '-q', '-r', zip, '.'], { cwd: output, stdio: 'inherit' });

console.log(`ok  Chrome extension assembled at ${output}`);
console.log(`ok  Chrome Web Store package written to ${zip}`);
