// Install the locked dependencies in codex/markdown-renderer, then run this file with Node.
import {createRequire} from 'node:module';
import {fileURLToPath} from 'node:url';
import path from 'node:path';
import fs from 'node:fs/promises';
const directory = path.dirname(fileURLToPath(import.meta.url));
const repository = path.resolve(directory, '../..');
const modules = path.join(repository, 'codex/markdown-renderer/node_modules');
const require = createRequire(path.join(modules, '../package.json'));
const {build} = require('esbuild');
const output = path.join(repository, 'app/src/main/assets/markdown');
await fs.rm(output, {recursive: true, force: true});
await fs.mkdir(output, {recursive: true});
const result = await build({entryPoints: [path.join(directory, 'reader.js')], outdir: output,
  bundle: true, splitting: true, format: 'esm', platform: 'browser', target: ['chrome90'],
  minify: true, legalComments: 'external', nodePaths: [modules], metafile: true,
  entryNames: '[name]', chunkNames: 'chunk-[hash]'});
for (const file of ['index.html','reader.css','theme.json']) await fs.copyFile(path.join(directory, file), path.join(output, file));
await fs.copyFile(path.join(modules, 'katex/dist/katex.min.css'), path.join(output, 'katex.min.css'));
await fs.cp(path.join(modules, 'katex/dist/fonts'), path.join(output, 'fonts'), {recursive: true});
const licenses = new Set();
for (const input of Object.keys(result.metafile.inputs)) {
  const absolute = path.resolve(input);
  let dir = path.dirname(absolute);
  while (dir.startsWith(modules)) {
    try { const pkg = JSON.parse(await fs.readFile(path.join(dir, 'package.json'), 'utf8')); if (pkg.name) { licenses.add(dir); break; } } catch (_) {}
    dir = path.dirname(dir);
  }
}
let notices = '# Bundled Markdown reader dependencies\n\n';
for (const dir of [...licenses].sort()) {
  const pkg = JSON.parse(await fs.readFile(path.join(dir, 'package.json'), 'utf8'));
  notices += `\n## ${pkg.name} ${pkg.version} (${pkg.license || 'see license'})\n\n`;
  for (const name of (await fs.readdir(dir)).filter(name => /^(license|copying|notice)(\.|$)/i.test(name))) {
    if ((await fs.stat(path.join(dir,name))).isFile()) notices += (await fs.readFile(path.join(dir,name),'utf8')) + '\n';
  }
}
await fs.writeFile(path.join(output, 'THIRD_PARTY_NOTICES.txt'), notices);
await fs.writeFile(path.join(repository, 'codex/markdown-renderer/bundle-meta.json'), JSON.stringify(result.metafile));
console.log(`Built offline Markdown reader (${Object.keys(result.metafile.outputs).length} files).`);
