// Official image invokes this once on its fresh data volume; never print passwords.
const env = process.env;
const applicationDb = env.ZOO_DB;
const testDb = env.ZOO_TEST_DB;
for (const name of [applicationDb, testDb]) {
  if (!/^digital_zoo[a-z0-9_]*$/.test(name)) throw new Error('Unsafe Mongo application database name');
}
const accounts = [
  [applicationDb, 'digital_zoo_app', env.ZOO_APP_PASSWORD, 'readWrite'],
  [applicationDb, 'digital_zoo_migrator', env.ZOO_MIGRATION_PASSWORD, 'dbOwner'],
  [testDb, 'digital_zoo_test_app', env.ZOO_TEST_APP_PASSWORD, 'readWrite'],
  [testDb, 'digital_zoo_test_migrator', env.ZOO_TEST_MIGRATION_PASSWORD, 'dbOwner'],
];
for (const [database, user, password, role] of accounts) {
  if (!/^[A-Za-z0-9_-]{24,128}$/.test(password || '')) throw new Error('A random URL-safe Mongo account password is required');
  db.getSiblingDB(database).createUser({user, pwd: password, roles: [{role, db: database}]});
}
