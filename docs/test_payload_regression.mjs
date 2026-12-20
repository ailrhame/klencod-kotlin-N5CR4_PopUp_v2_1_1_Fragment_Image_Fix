import assert from 'node:assert/strict';

const sample = {
  version: 2,
  name: 'اختبار N5CR4',
  messages: ['هذه رسالتي الأولى', 'هذه رسالتي الثانية'],
  repeat: 'رسالة متكررة',
  count: 2,
  pause: 0,
  url: '',
  image: 'data:image/jpeg;base64,' + 'A'.repeat(40000)
};
const encoded = Buffer.from(JSON.stringify(sample), 'utf8').toString('base64url');

function extractPayload(hash) {
  const rawHash = hash.startsWith('#') ? hash.slice(1) : hash;
  const fragmentParams = new URLSearchParams(rawHash);
  if (fragmentParams.has('payload')) return fragmentParams.get('payload');
  const candidates = [rawHash];
  try { candidates.push(decodeURIComponent(rawHash)); } catch {}
  for (const candidate of candidates) {
    const normalized = candidate.replace(/^#/, '').replace(/^\?/, '');
    const match = normalized.match(/(?:^|&)payload=([^&]*)/i);
    if (match) {
      try { return decodeURIComponent(match[1].replace(/\+/g, '%2B')); }
      catch { return match[1]; }
    }
    const whole = normalized.match(/^payload%3D(.+)$/i);
    if (whole) {
      try { return decodeURIComponent(whole[1].replace(/\+/g, '%2B')); }
      catch { return whole[1]; }
    }
  }
  return null;
}

for (const hash of [`#payload=${encoded}`, `#payload%3D${encoded}`, `#${encodeURIComponent(`payload=${encoded}`)}`]) {
  const extracted = extractPayload(hash);
  assert.ok(extracted, `payload should be extracted from ${hash.slice(0, 24)}`);
  const decoded = JSON.parse(Buffer.from(extracted, 'base64url').toString('utf8'));
  assert.equal(decoded.name, sample.name);
  assert.deepEqual(decoded.messages, sample.messages);
  assert.equal(decoded.image, sample.image);
}
assert.equal(extractPayload('#payload%253Dbroken'), 'broken');
console.log('PASS: raw, encoded-equals, and URI-encoded payload fragments preserve messages and image data.');
