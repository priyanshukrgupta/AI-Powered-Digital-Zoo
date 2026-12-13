// Negative-only validation probes: every attempted write must fail with code 121.
// No valid fixture is inserted, no data is removed, and production-style DB names are refused.
const path = require('node:path');
const base = path.resolve(process.env.MONGODB_MIGRATIONS_DIR || 'database/mongodb/migrations');
const runner = require(path.join(base, '..', 'lib', 'migrations.cjs'));
function failProbe(message) {
  throw Object.assign(new Error(message), { safeMigrationError: true });
}

async function main() {
  const uri = process.env.MONGODB_URI || process.env.MONGODB_MIGRATION_URI;
  if (!uri) failProbe('MONGODB_URI_REQUIRED');
  const connection = await new Mongo(uri);
  const target = runner.targetDatabase(connection, process.env);
  if (!/^digital_zoo_[a-z0-9_]+_test$/.test(target.getName())) failProbe('VALIDATION_PROBE_REQUIRES_ISOLATED_TEST_DATABASE');
  await runner.verifyAll(target, runner.readMigrations(base));
  const now = new Date();
  const id = '70000000-0000-4000-8000-000000000001';
  const baseAnimal = { _id: id, animalId: id, schemaVersion: NumberInt(1), sourceRevision: NumberLong('1'), lifecycle: 'ARCHIVED', isDemo: true, createdAt: now, updatedAt: now };
  const cases = [
    ['animal_educational_content', 'UUID_MISMATCH', { ...baseAnimal, animalId: '70000000-0000-4000-8000-000000000002' }],
    ['animal_educational_content', 'PUBLISHED_ENGLISH_REQUIRED', { ...baseAnimal, lifecycle: 'PUBLISHED' }],
    ['animal_educational_content', 'NO_AI_FIELDS', { ...baseAnimal, embeddings: [0.1, 0.2] }],
    ['animal_educational_content', 'BSON_LONG_REQUIRED', { ...baseAnimal, sourceRevision: NumberInt(1) }],
    ['animal_media_metadata', 'SQL_FILE_METADATA_NOT_DUPLICATED', { ...baseAnimal, storageKey: 'prohibited-path' }],
    ['zoo_knowledge_documents', 'REAL_CHECKSUM_REQUIRED', { _id: id, schemaVersion: NumberInt(1), documentRevision: NumberInt(1), status: 'DRAFT', language: 'en', title: 'Validation rejection probe', documentType: 'FAQ', sections: [], source: { kind: 'CURATED', reference: 'validation-probe', checksum: 'placeholder' }, visibility: 'INTERNAL', isDemo: true, createdAt: now, updatedAt: now }],
    ['zoo_knowledge_chunks', 'NO_FABRICATED_EMBEDDINGS', { _id: '0'.repeat(64), documentId: id, schemaVersion: NumberInt(1), documentRevision: NumberInt(1), language: 'en', ordinal: NumberInt(0), text: 'Validation rejection probe', sectionKeys: [], checksum: '0'.repeat(64), createdAt: now, embedding: [0.1] }],
  ];
  let rejected = 0;
  for (const [name, code, value] of cases) {
    try {
      await target.getCollection(name).insertOne(value);
    } catch (error) {
      if (error.code === 121) { rejected += 1; continue; }
      failProbe(`VALIDATION_PROBE_DEPENDENCY_FAILED: ${code}, server code ${error.code || 'UNAVAILABLE'}`);
    }
    failProbe(`INVALID_DOCUMENT_ACCEPTED: ${code}; isolate this test database and inspect the validator`);
  }
  return { status: 'PASSED', expectedRejections: cases.length, actualRejections: rejected, validDocumentsInserted: 0 };
}

main().then((result) => {
  print(JSON.stringify(result));
}).catch((error) => {
  console.error(error.safeMigrationError ? error.message : `MONGO_VALIDATION_PROBE_FAILED (code ${error.code || 'UNAVAILABLE'})`);
  quit(1);
});
