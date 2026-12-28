import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createThemeCatalog } from './theme-catalog.mjs';

const clusterWidgetsRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const themes = createThemeCatalog(clusterWidgetsRoot);
const requiredFolders = [
  'source/v1.0/default',
  'source/v1.0/minimalist',
  'source/v1.0/ApexGT',
  'source/v1.0/G20',
  'source/v1.0/VectorGT',
  'source/v1.0/RR',
  'Themes/SportRed',
  'Themes/SportRedLite',
];

const missingFolders = requiredFolders.filter(
  (requiredFolder) => !themes.some((theme) => theme.folder === requiredFolder),
);

// These themes navigate by themselves and read canonical keys only.
const wrongIntegration = ['source/v1.0/ApexGT', 'source/v1.0/G20', 'source/v1.0/VectorGT', 'source/v1.0/RR'].filter((folder) => {
  const theme = themes.find((candidate) => candidate.folder === folder);
  return theme?.keyboard !== 'none' || theme?.telemetry !== 'injected';
});

// Every picture named by <thumbnails> travels with the package, same as in the source.
const stalePreviews = themes.filter((theme) => theme.kind === 'source-v1').flatMap((theme) => {
  const source = path.join(clusterWidgetsRoot, theme.folder);
  const published = path.join(clusterWidgetsRoot, 'Themes/v1.0', theme.folderName === 'default' ? 'Default' : theme.folderName);
  const names = fs.readFileSync(path.join(source, 'theme.xml'), 'utf8').match(/<thumbnails>([^<]*)</)?.[1].split(',') ?? [];
  return names.map((name) => name.trim()).filter((name) => {
    const files = [source, published].map((folder) => path.join(folder, name));
    return !files.every(fs.existsSync) || !fs.readFileSync(files[0]).equals(fs.readFileSync(files[1]));
  }).map((name) => `${theme.folder}/${name}`);
});
if (stalePreviews.length > 0) {
  console.error(`Prévias ausentes ou desatualizadas no pacote: ${stalePreviews.join(', ')}`);
  process.exitCode = 1;
}

if (missingFolders.length > 0 || wrongIntegration.length > 0) {
  console.error(`Catálogo inválido. Pastas ausentes: ${missingFolders.join(', ')}`);
  if (wrongIntegration.length > 0) {
    console.error(`Devem usar telemetria injetada sem navegação duplicada no Theme Lab: ${wrongIntegration.join(', ')}`);
  }
  process.exitCode = 1;
} else {
  console.log(`Catálogo válido: ${themes.length} temas encontrados.`);
  for (const theme of themes) {
    console.log(`- ${theme.label} ${theme.version} [${theme.kind}] -> ${theme.folder}`);
  }
}
