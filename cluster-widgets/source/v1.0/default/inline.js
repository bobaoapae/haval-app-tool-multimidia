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

        if (fs.existsSync(fullJsPath)) {
          fs.unlinkSync(fullJsPath);
        }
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
        fs.unlinkSync(filePath);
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

// The pictures the Telas card cycles through (theme.xml <thumbnails>, cluster-widgets/dev/capture-thumbnails.py)
function copyPreviews(destination) {
  fs.readdirSync(__dirname).filter(function (f) { return /^thumb-\d+\.webp$/.test(f); }).forEach(function (f) {
    fs.copyFileSync(path.join(__dirname, f), path.join(destination, f));
  });
}

// Copy to Android assets (default theme only)
var androidRawPath = path.join(__dirname, '..', '..', '..', '..', 'app', 'src', 'main', 'res', 'raw', 'app.html');
var androidAssetsThemeXmlPath = path.join(__dirname, '..', '..', '..', '..', 'app', 'src', 'main', 'assets', 'Default', 'theme.xml');
var themeXmlSourcePath = path.join(__dirname, 'theme.xml');
try {
  fs.copyFileSync(appOutputPath, androidRawPath);
  console.log(`✅ Copiado app.html para Android res/raw: ${androidRawPath}`);
  if (fs.existsSync(themeXmlSourcePath)) {
    fs.mkdirSync(path.dirname(androidAssetsThemeXmlPath), { recursive: true });
    fs.copyFileSync(themeXmlSourcePath, androidAssetsThemeXmlPath);
    console.log(`✅ Copiado theme.xml para Android assets: ${androidAssetsThemeXmlPath}`);
  }
  var thumbSrc = path.join(__dirname, 'thumbnail.png');
  var androidAssetsThumbPath = path.join(__dirname, '..', '..', '..', '..', 'app', 'src', 'main', 'assets', 'Default', 'thumbnail.png');
  if (fs.existsSync(thumbSrc)) {
    fs.copyFileSync(thumbSrc, androidAssetsThumbPath);
    console.log(`✅ Copiado thumbnail.png para Android assets: ${androidAssetsThumbPath}`);
  }
  copyPreviews(path.dirname(androidAssetsThumbPath));
} catch (err) {
  console.error(`❌ Erro ao copiar para Android assets/res: ${err.message}`);
}

// Copy to Themes/v1.0/Default folder
var themesOutputPath = path.join(__dirname, '..', '..', '..', 'Themes', 'v1.0', 'Default', 'index.html');
var themeXmlSourcePath = path.join(__dirname, 'theme.xml');
var themeXmlDestPath = path.join(__dirname, '..', '..', '..', 'Themes', 'v1.0', 'Default', 'theme.xml');
try {
  fs.mkdirSync(path.dirname(themesOutputPath), { recursive: true });
  fs.copyFileSync(appOutputPath, themesOutputPath);
  console.log(`✅ Copiado para Themes: ${themesOutputPath}`);
  if (fs.existsSync(themeXmlSourcePath)) {
    fs.copyFileSync(themeXmlSourcePath, themeXmlDestPath);
    console.log(`✅ Copiado theme.xml para Themes: ${themeXmlDestPath}`);
  }
  var thumbSrcThemes = path.join(__dirname, 'thumbnail.png');
  var thumbDestThemes = path.join(__dirname, '..', '..', '..', 'Themes', 'v1.0', 'Default', 'thumbnail.png');
  if (fs.existsSync(thumbSrcThemes)) {
    fs.copyFileSync(thumbSrcThemes, thumbDestThemes);
    console.log(`✅ Copiado thumbnail.png para Themes: ${thumbDestThemes}`);
  }
  copyPreviews(path.dirname(thumbDestThemes));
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
    fs.unlinkSync(cssPath);
    console.log(`✅ CSS removido: ${cssFile}`);
  }
});

console.log('🎉 Build completo! Arquivos gerados:');
console.log('  📄 dist/app.html (unificado)');
console.log('  📄 res/raw/app.html (Android)');
// Named index.html because that is what Default's theme.xml declares as <mainFile>.
// Emitting a second copy under another name only creates a stale twin that nothing loads.
console.log('  📄 Themes/v1.0/Default/index.html');
