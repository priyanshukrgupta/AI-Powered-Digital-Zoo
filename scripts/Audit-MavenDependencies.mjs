// Queries public dependency coordinates only. Does not read .env or application records.
import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const tree = await fs.readFile(path.join(root, 'docs/verification/backend-dependency-tree.txt'), 'utf8');
const queries = [];
for (const line of tree.split(/\r?\n/)) {
  const match = line.match(/([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+):jar:(?:([A-Za-z0-9_.-]+):)?([A-Za-z0-9_.-]+):(compile|runtime|test)/);
  if (!match) continue;
  const [, group, artifact, , version] = match;
  queries.push({ package: { ecosystem: 'Maven', name: `${group}:${artifact}` }, version });
}
if (queries.length === 0 || queries.length > 1000) throw new Error('Unexpected dependency tree; regenerate it with Invoke-Backend -Task Dependencies');
const findings = [];
for (let offset = 0; offset < queries.length; offset += 100) {
  const batch = queries.slice(offset, offset + 100);
  const response = await fetch('https://api.osv.dev/v1/querybatch', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ queries: batch }), signal: AbortSignal.timeout(30000),
  });
  if (!response.ok) throw new Error(`Advisory service returned HTTP ${response.status}; audit is incomplete`);
  const { results } = await response.json();
  if (!Array.isArray(results) || results.length !== batch.length) throw new Error('Incomplete advisory response');
  results.forEach((result, index) => {
    if (result.vulns?.length) findings.push({ package: batch[index].package.name, version: batch[index].version,
      advisories: result.vulns.map(vulnerability => vulnerability.id) });
  });
}
const report = { source: 'https://api.osv.dev/v1/querybatch', checkedAtUtc: new Date().toISOString(),
  artifactsChecked: queries.length, affectedArtifacts: findings,
  scope: 'Resolved application/test Maven artifacts only. Excludes build plugins, JDK, OS and container layers. Findings require applicability review; no absence-of-risk guarantee.' };
await fs.writeFile(path.join(root, 'docs/verification/backend-security-audit.json'), JSON.stringify(report, null, 2) + '\n');
console.log(JSON.stringify({ artifactsChecked: queries.length, affectedArtifacts: findings }, null, 2));
