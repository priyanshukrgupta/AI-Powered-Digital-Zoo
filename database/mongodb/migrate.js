// Run from the repository root with mongosh --nodb --quiet --file database/mongodb/migrate.js.
// Credentials belong in MONGODB_MIGRATION_URI, never command-line arguments or this file.
const path = require('node:path');
const base = path.resolve(process.env.MONGODB_MIGRATIONS_DIR || 'database/mongodb/migrations');
const runner = require(path.join(base, '..', 'lib', 'migrations.cjs'));
async function main() {
  if (!process.env.MONGODB_MIGRATION_URI) throw Object.assign(new Error('MONGODB_MIGRATION_URI_REQUIRED'), { safeMigrationError: true });
  const connection = await new Mongo(process.env.MONGODB_MIGRATION_URI);
  const target = runner.targetDatabase(connection, process.env);
  return runner.migrate(target, runner.readMigrations(base));
}

main().then((result) => {
  print(JSON.stringify(result));
}).catch((error) => {
  // Do not print full driver exceptions, documents, URIs, or authentication details.
  console.error(error.safeMigrationError ? error.message : `MONGO_MIGRATION_FAILED (code ${error.code || 'UNAVAILABLE'}); inspect the dependency and migration configuration`);
  quit(1);
});
