// Read-only contract/history verification; does not create or repair collections.
const path = require('node:path');
const base = path.resolve(process.env.MONGODB_MIGRATIONS_DIR || 'database/mongodb/migrations');
const runner = require(path.join(base, '..', 'lib', 'migrations.cjs'));
async function main() {
  const uri = process.env.MONGODB_URI || process.env.MONGODB_MIGRATION_URI;
  if (!uri) throw Object.assign(new Error('MONGODB_URI_REQUIRED'), { safeMigrationError: true });
  const connection = await new Mongo(uri);
  const target = runner.targetDatabase(connection, process.env);
  return runner.verifyAll(target, runner.readMigrations(base));
}

main().then((result) => {
  print(JSON.stringify(result));
}).catch((error) => {
  console.error(error.safeMigrationError ? error.message : `MONGO_VERIFICATION_FAILED (code ${error.code || 'UNAVAILABLE'}); inspect dependency connectivity and grants`);
  quit(1);
});
