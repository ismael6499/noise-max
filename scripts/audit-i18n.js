const fs = require('fs');
const path = require('path');

function extractKeys(xmlPath) {
  const xml = fs.readFileSync(xmlPath, 'utf8');
  const keys = new Set();
  const regex = /<string\s+name="([^"]+)"/g;
  let match;
  while ((match = regex.exec(xml)) !== null) {
    keys.add(match[1]);
  }
  return keys;
}

function auditModule(moduleName) {
  const baseDir = path.join(__dirname, '..', moduleName, 'src', 'main', 'res');
  const enPath = path.join(baseDir, 'values', 'strings.xml');
  const esPath = path.join(baseDir, 'values-es', 'strings.xml');

  const enKeys = extractKeys(enPath);
  const esKeys = extractKeys(esPath);

  const missingInEs = [...enKeys].filter((k) => !esKeys.has(k));
  const extraInEs = [...esKeys].filter((k) => !enKeys.has(k));

  console.log(`[${moduleName}] EN keys: ${enKeys.size}, ES keys: ${esKeys.size}`);
  if (missingInEs.length > 0 || extraInEs.length > 0) {
    if (missingInEs.length > 0) {
      console.error(`  Missing in values-es/strings.xml: ${missingInEs.join(', ')}`);
    }
    if (extraInEs.length > 0) {
      console.error(`  Extra in values-es/strings.xml: ${extraInEs.join(', ')}`);
    }
    return false;
  }
  console.log(`  OK: 100% key parity`);
  return true;
}

const okTv = auditModule('tv');
const okMobile = auditModule('mobile');

if (!okTv || !okMobile) {
  process.exit(1);
}
console.log('All modules passed i18n parity check.');
