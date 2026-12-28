var fs = require('fs');
var path = require('path');

// Função para processar um HTML e inlinear CSS/JS
function processHtml(htmlPath, outputPath) {
  console.log(`🔄 Processando: ${htmlPath}`);

  if (!fs.existsSync(htmlPath)) {
    console.log(`❌ Arquivo não encontrado: ${htmlPath}`);
    return;
  }

  var htmlContent = fs.readFileSync(htmlPath, 'utf8');

  // Inline CSS
  var cssRegex = /<link[^>]*href=([^>\s]+\.css)[^>]*>/g;
  var cssMatch;
  while ((cssMatch = cssRegex.exec(htmlContent)) !== null) {
    var cssPath = cssMatch[1].replace(/['"]/g, '');

    // Converte caminho relativo para absoluto, removendo barra inicial se existir
    var cleanCssPath = cssPath.startsWith('/') ? cssPath.substring(1) : cssPath;
    var fullCssPath;

    if (cleanCssPath.startsWith('src/')) {
      fullCssPath = path.join(__dirname, cleanCssPath);
    } else {
      fullCssPath = path.join(__dirname, 'dist', cleanCssPath);
    }

    if (fs.existsSync(fullCssPath)) {
      var cssContent = fs.readFileSync(fullCssPath, 'utf8');
      htmlContent = htmlContent.split(cssMatch[0]).join('<style>' + cssContent + '</style>');
      console.log('✅ CSS inlined:', cssPath);
    }
  }

  // Inline JavaScript
  var jsRegex = /<script\s+([^>]*?)src=["']?([^"'\s>]+\.js)["']?([^>]*?)><\/script>/gi;
  var jsMatch;
  console.log('🔍 Buscando scripts para inlinear...');
  while ((jsMatch = jsRegex.exec(htmlContent)) !== null) {
    console.log(`✨ Tag de script encontrada: ${jsMatch[0]}`);
    var beforeSrc = jsMatch[1];
    var jsPath = jsMatch[2];
    var afterSrc = jsMatch[3];

    // Remove leading slash for local file resolution
    var cleanJsPath = jsPath.startsWith('/') ? jsPath.substring(1) : jsPath;
    var fullJsPath = path.join(__dirname, 'dist', cleanJsPath);
    console.log(`🔍 Tentando inlinear JS: ${jsPath} -> ${fullJsPath}`);

      if (fs.existsSync(fullJsPath)) {
        console.log(`✅ JS encontrado: ${fullJsPath}`);
        var jsContent = fs.readFileSync(fullJsPath, 'utf8');

        // Remove sourcemap comments to avoid browser trying to load missing files
        jsContent = jsContent.replace(/\/\/# sourceMappingURL=.*/g, '');

        // Reconstitute attributes, looking for type="module"
        var attributes = (beforeSrc + ' ' + afterSrc).trim();
        var isModule = attributes.includes('type="module"') || attributes.includes('type=module');

        var scriptTag = isModule ? '<script type="module">' : '<script>';
        var replacement = scriptTag + jsContent + '</script>';

        // Use split/join to avoid $ special characters in jsContent when using .replace()
        htmlContent = htmlContent.split(jsMatch[0]).join(replacement);

        // if (fs.existsSync(fullJsPath)) {
        //   fs.unlinkSync(fullJsPath);
        // }
        console.log('✅ JS inlined:', jsPath + (isModule ? ' (as module)' : ''));
      }
  }

  // Salva o HTML processado
  fs.writeFileSync(outputPath, htmlContent, 'utf8');
  console.log(`✅ HTML gerado: ${outputPath}`);
}

// Função para inlinear assets dinâmicos (CSS referenciados no JS)
function inlineDynamicAssets(htmlPath) {
  console.log(`🔍 Buscando assets dinâmicos em: ${htmlPath}`);
  var htmlContent = fs.readFileSync(htmlPath, 'utf8');
  var distDir = path.join(__dirname, 'dist');
  var files = fs.readdirSync(distDir);

  var changed = false;
  files.forEach(file => {
    if (file.endsWith('.css') && !file.includes('.map')) {
      // Se o nome do arquivo aparece no HTML (provavelmente dentro do JS inlined)
      if (htmlContent.includes(file)) {
        var filePath = path.join(distDir, file);
        var content = fs.readFileSync(filePath, 'utf8');
        var base64 = Buffer.from(content).toString('base64');
        var dataUri = `data:text/css;base64,${base64}`;

        // Pattern 1: module.bundle.resolve("filename") [optionally with + "?" + Date.now()]
        // We match up to the end of the expression (comma, semicolon, closing paren)
        const escapedFile = file.replace(/\./g, '\\.');
        const resolveRegex = new RegExp(`module\\.bundle\\.resolve\\((['"])${escapedFile}(['"])\\)([^,;\\n\\r)]*)`, 'g');

        if (resolveRegex.test(htmlContent)) {
          console.log(`📦 Inlining dynamic asset (wrapped-robust): ${file}`);
          // Replace the entire resolution call (including any appended query params) with just the Data URI
          htmlContent = htmlContent.replace(resolveRegex, `"${dataUri}"`);
          changed = true;
        }

        // Pattern 2: importmap leading slash
        const importMapRegex = new RegExp(`(['"]):\\s*(['"])/${escapedFile}(['"])`, 'g');
        if (importMapRegex.test(htmlContent)) {
          console.log(`📦 Inlining dynamic asset (regex-importmap): ${file}`);
          htmlContent = htmlContent.replace(importMapRegex, `$1:$2${dataUri}$3`);
          changed = true;
        }

        // Pattern 3: Fallback simple quoted string
        const plainRegex = new RegExp(`(['"])([\\./]*)${escapedFile}(['"])`, 'g');
        if (plainRegex.test(htmlContent)) {
          console.log(`📦 Inlining dynamic asset (regex-plain): ${file}`);
          htmlContent = htmlContent.replace(plainRegex, `$1${dataUri}$3`);
          changed = true;
        }

        // Remove o arquivo CSS original pois agora está inlined
        // fs.unlinkSync(filePath);
      }
    }
  });

  if (changed) {
    fs.writeFileSync(htmlPath, htmlContent, 'utf8');
    console.log(`✅ Assets dinâmicos inlined em: ${htmlPath}`);
  }
}

// Process index.html to app.html
console.log('🚀 Iniciando build unificado...');

var indexHtmlPath = path.join(__dirname, 'dist', 'index.html');
var appOutputPath = path.join(__dirname, 'dist', 'app.html');
processHtml(indexHtmlPath, appOutputPath);

// Inline dynamic assets (css referenced in JS)
inlineDynamicAssets(appOutputPath);

// Copy to Themes/v1.0/minimalist folder.
// Unlike Default, this theme is NOT bundled into the APK (no res/raw, no
// assets/) - it is downloaded on demand, so Themes/ is its only destination.
// theme.xml has to travel with app.html: it carries the <version> the updater
// compares against, so shipping a new app.html beside a stale theme.xml means
// the car never sees the update.
var themesDir = path.join(__dirname, '..', '..', '..', 'Themes', 'v1.0', 'minimalist');
var themesOutputPath = path.join(themesDir, 'app.html');
var themeXmlSourcePath = path.join(__dirname, 'theme.xml');
var themeXmlDestPath = path.join(themesDir, 'theme.xml');
try {
  fs.mkdirSync(themesDir, { recursive: true });
  fs.copyFileSync(appOutputPath, themesOutputPath);
  console.log(`✅ Copiado para Themes: ${themesOutputPath}`);
  if (fs.existsSync(themeXmlSourcePath)) {
    fs.copyFileSync(themeXmlSourcePath, themeXmlDestPath);
    console.log(`✅ Copiado theme.xml para Themes: ${themeXmlDestPath}`);
  } else {
    console.warn(`⚠️ theme.xml não encontrado em ${themeXmlSourcePath}`);
  }
  var thumbSrc = path.join(__dirname, 'thumbnail.png');
  var thumbDest = path.join(themesDir, 'thumbnail.png');
  if (fs.existsSync(thumbSrc)) {
    fs.copyFileSync(thumbSrc, thumbDest);
    console.log(`✅ Copiado thumbnail.png para Themes: ${thumbDest}`);
  }
  // The pictures the Telas card cycles through (theme.xml <thumbnails>, dev/capture-thumbnails.py)
  fs.readdirSync(__dirname).filter(function (f) { return /^thumb-\d+\.webp$/.test(f); }).forEach(function (f) {
    fs.copyFileSync(path.join(__dirname, f), path.join(themesDir, f));
  });
  var bgSrc = path.join(__dirname, 'src', 'assets', 'car-bg.png');
  var bgDest = path.join(themesDir, 'car-bg.png');
  if (fs.existsSync(bgSrc)) {
    fs.copyFileSync(bgSrc, bgDest);
    console.log(`✅ Copiado car-bg.png para Themes: ${bgDest}`);
  }
  // Settings-dialog previews named by theme.xml <optionImages>; the package is
  // flat, so they travel next to theme.xml. Regenerate with
  // scripts/make-traction-previews.py.
  var previewsDir = path.join(__dirname, 'src', 'assets', 'previews');
  if (fs.existsSync(previewsDir)) {
    fs.readdirSync(previewsDir).filter(function (f) { return /\.(webp|png|gif)$/i.test(f); }).forEach(function (f) {
      fs.copyFileSync(path.join(previewsDir, f), path.join(themesDir, f));
      console.log(`✅ Copiado ${f} para Themes`);
    });
  }
} catch (err) {
  console.error(`❌ Erro ao copiar para Themes: ${err.message}`);
}

// Remove pasta assets vazia
var assetsDir = path.join(__dirname, 'dist', 'assets');
if (fs.existsSync(assetsDir)) {
  var files = fs.readdirSync(assetsDir);
  if (files.length === 0) {
    fs.rmdirSync(assetsDir);
    console.log('✅ Pasta assets removida');
  }
}

// Remove arquivos CSS originais
var cssFiles = ['night.style.css', 'light.style.css', 'style.css'];
cssFiles.forEach(function(cssFile) {
  var cssPath = path.join(__dirname, 'dist', cssFile);
  if (fs.existsSync(cssPath)) {
    // fs.unlinkSync(cssPath);
    console.log(`✅ CSS removido: ${cssFile}`);
  }
});

console.log('🎉 Build completo! Arquivos gerados:');
console.log('  📄 dist/app.html (unificado)');
console.log('  📄 Themes/v1.0/minimalist/app.html');
