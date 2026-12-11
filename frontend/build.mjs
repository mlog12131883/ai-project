import { copyFile, mkdir } from 'node:fs/promises';
import { build } from 'esbuild';

await mkdir('dist', { recursive: true });
await Promise.all([
  build({
    entryPoints: ['main.jsx'],
    outfile: 'dist/desk.js',
    bundle: true,
    minify: true,
  }),
  copyFile('index.html', 'dist/index.html'),
  copyFile('desk.css', 'dist/desk.css'),
]);
