/* Shared by mongosh entry points and the Node contract check. No connection strings here. */
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

function fail(code, context) {
  const error = new Error(`${code}${context ? `: ${context}` : ''}`);
  error.safeMigrationError = true;
  throw error;
}

function stable(value) {
  if (Array.isArray(value)) return value.map(stable);
  if (value && typeof value === 'object') {
    return Object.fromEntries(Object.keys(value).sort().map((key) => [key, stable(value[key])]));
  }
  return value;
}

function same(left, right) {
  return JSON.stringify(stable(left)) === JSON.stringify(stable(right));
}

function migrationId(version) {
  return `V${String(version).padStart(3, '0')}`;
}

function readMigrations(directory) {
  const names = fs.readdirSync(directory).filter((name) => /^V\d{3,}__[a-z0-9_]+\.json$/.test(name)).sort();
  if (names.length === 0) fail('MIGRATIONS_NOT_FOUND');
  const seen = new Set();
  return names.map((name) => {
    const bytes = fs.readFileSync(path.join(directory, name));
    const spec = JSON.parse(bytes.toString('utf8'));
    if (!Number.isInteger(spec.version) || spec.version < 1 || seen.has(spec.version)) {
      fail('INVALID_MIGRATION_VERSION', name);
    }
    seen.add(spec.version);
    if (!name.startsWith(`${migrationId(spec.version)}__`)) fail('MIGRATION_FILENAME_VERSION_MISMATCH', name);
    if (typeof spec.description !== 'string' || !spec.description || !Array.isArray(spec.collections)) {
      fail('INVALID_MIGRATION_FORMAT', name);
    }
    const collectionNames = new Set();
    for (const collection of spec.collections) {
      if (!/^[a-z][a-z0-9_]+$/.test(collection.name) || collectionNames.has(collection.name)) {
        fail('INVALID_OR_DUPLICATE_COLLECTION', name);
      }
      collectionNames.add(collection.name);
      if (!collection.validator || collection.validationLevel !== 'strict' || collection.validationAction !== 'error') {
        fail('VALIDATOR_MUST_BE_STRICT_ERROR', collection.name);
      }
      if (!Array.isArray(collection.indexes)) fail('INVALID_INDEX_LIST', collection.name);
      const indexNames = new Set();
      for (const index of collection.indexes) {
        if (!index.name || index.name === '_id_' || indexNames.has(index.name) || !Object.keys(index.key || {}).length) {
          fail('INVALID_OR_DUPLICATE_INDEX', collection.name);
        }
        indexNames.add(index.name);
      }
    }
    return { ...spec, id: migrationId(spec.version), checksum: crypto.createHash('sha256').update(bytes).digest('hex') };
  }).sort((left, right) => left.version - right.version);
}

function targetDatabase(connection, environment) {
  const name = environment.MONGODB_DATABASE || (typeof connection.getName === 'function' ? connection.getName() : '');
  if (!/^[A-Za-z][A-Za-z0-9_]{2,63}$/.test(name) || ['admin', 'config', 'local', 'test'].includes(name.toLowerCase())) {
    fail('UNSAFE_MIGRATION_DATABASE_NAME');
  }
  return typeof connection.getDB === 'function' ? connection.getDB(name) : connection.getSiblingDB(name);
}

function validationOptions(spec) {
  return { validator: spec.validator, validationLevel: spec.validationLevel, validationAction: spec.validationAction };
}

function actualValidation(info) {
  const options = info.options || {};
  if (options.capped || options.timeseries || options.viewOn || options.collation) {
    fail('UNEXPECTED_COLLECTION_OPTIONS', info.name);
  }
  return { validator: options.validator || {}, validationLevel: options.validationLevel || 'strict', validationAction: options.validationAction || 'error' };
}

function keyEquals(left, right) {
  // Compound index field order is significant; never sort index keys.
  return JSON.stringify(Object.entries(left)) === JSON.stringify(Object.entries(right));
}

function indexMatches(actual, expected) {
  return keyEquals(actual.key, expected.key)
    && Boolean(actual.unique) === Boolean(expected.unique)
    && !actual.sparse && !actual.partialFilterExpression
    && actual.expireAfterSeconds === undefined && !actual.hidden && !actual.collation;
}

async function inspectCollection(database, spec, allowMissingIndexes = false) {
  const infos = await database.getCollectionInfos({ name: spec.name });
  if (infos.length !== 1) fail('COLLECTION_MISSING', spec.name);
  if (!same(actualValidation(infos[0]), validationOptions(spec))) fail('COLLECTION_VALIDATOR_DRIFT', spec.name);
  const indexes = await database.getCollection(spec.name).getIndexes();
  for (const actual of indexes) {
    if (actual.name === '_id_') continue;
    const expected = spec.indexes.find((index) => index.name === actual.name);
    if (!expected || !indexMatches(actual, expected)) fail('COLLECTION_INDEX_DRIFT', `${spec.name}/${actual.name}`);
  }
  for (const expected of spec.indexes) {
    const actual = indexes.find((index) => index.name === expected.name);
    if (!actual && !allowMissingIndexes) fail('COLLECTION_INDEX_MISSING', `${spec.name}/${expected.name}`);
  }
}

async function verifyHistory(database, migrations) {
  const history = database.getCollection('_platform_migrations');
  const historyCursor = await history.find({ _id: { $ne: '__lock__' } });
  const records = await historyCursor.toArray();
  for (const record of records) {
    const file = migrations.find((migration) => migration.id === record._id);
    if (!file) fail('APPLIED_MIGRATION_FILE_MISSING', String(record._id));
    if (record.checksum !== file.checksum || record.version !== file.version) fail('MIGRATION_CHECKSUM_MISMATCH', file.id);
  }
  let pendingSeen = false;
  for (const migration of migrations) {
    const applied = records.some((record) => record._id === migration.id);
    if (!applied) pendingSeen = true;
    if (applied && pendingSeen) fail('NONCONTIGUOUS_MIGRATION_HISTORY', migration.id);
  }
  return records;
}

async function verifyAll(database, migrations) {
  const records = await verifyHistory(database, migrations);
  if (records.length !== migrations.length) fail('PENDING_MIGRATIONS');
  const latest = new Map();
  for (const migration of migrations) for (const spec of migration.collections) latest.set(spec.name, spec);
  const counts = {};
  for (const spec of latest.values()) {
    await inspectCollection(database, spec);
    counts[spec.name] = await database.getCollection(spec.name).countDocuments({});
  }
  return { status: 'VERIFIED', migrations: migrations.length, collections: latest.size, explicitIndexes: [...latest.values()].reduce((count, spec) => count + spec.indexes.length, 0), documentCounts: counts };
}

async function migrate(database, migrations) {
  const history = database.getCollection('_platform_migrations');
  const owner = crypto.randomUUID();
  const leaseMillis = 300000;
  try {
    const lock = await history.findOneAndUpdate(
      { _id: '__lock__', $or: [{ leaseUntil: { $lte: new Date() } }, { leaseUntil: { $exists: false } }] },
      { $set: { owner, leaseUntil: new Date(Date.now() + leaseMillis) } },
      { upsert: true, returnDocument: 'after' },
    );
    if (!lock || lock.owner !== owner) fail('MIGRATION_LOCK_NOT_ACQUIRED');
  } catch (error) {
    if (error.code === 11000) fail('MIGRATION_ALREADY_RUNNING');
    throw error;
  }
  try {
    const records = await verifyHistory(database, migrations);
    const previous = new Map();
    for (const migration of migrations) {
      if (records.some((record) => record._id === migration.id)) {
        for (const spec of migration.collections) previous.set(spec.name, spec);
      }
    }
    // Applied schema is never silently repaired. Unknown drift requires operator review.
    for (const spec of previous.values()) await inspectCollection(database, spec);
    for (const migration of migrations) {
      if (records.some((record) => record._id === migration.id)) continue;
      for (const spec of migration.collections) {
        const renewed = await history.updateOne({ _id: '__lock__', owner }, { $set: { leaseUntil: new Date(Date.now() + leaseMillis) } });
        if (renewed.matchedCount !== 1) fail('MIGRATION_LEASE_LOST');
        const infos = await database.getCollectionInfos({ name: spec.name });
        const prior = previous.get(spec.name);
        if (!infos.length) {
          await database.createCollection(spec.name, validationOptions(spec));
        } else if (prior) {
          await inspectCollection(database, prior);
          const invalidCursor = await database.getCollection(spec.name).find({ $nor: [spec.validator] }, { _id: 1 });
          const limitedInvalidCursor = await invalidCursor.limit(1);
          const invalid = await limitedInvalidCursor.toArray();
          if (invalid.length) fail('EXISTING_DOCUMENTS_REJECT_NEW_VALIDATOR', spec.name);
          await database.runCommand({ collMod: spec.name, ...validationOptions(spec) });
        } else {
          // A resumed partially applied initial migration is permitted only if its schema matches.
          await inspectCollection(database, spec, true);
        }
        const invalidCursor = await database.getCollection(spec.name).find({ $nor: [spec.validator] }, { _id: 1 });
        const limitedInvalidCursor = await invalidCursor.limit(1);
        const invalid = await limitedInvalidCursor.toArray();
        if (invalid.length) fail('INVALID_EXISTING_DOCUMENT', spec.name);
        const existing = await database.getCollection(spec.name).getIndexes();
        for (const index of spec.indexes) {
          const sameName = existing.find((current) => current.name === index.name);
          if (sameName && !indexMatches(sameName, index)) fail('COLLECTION_INDEX_DRIFT', `${spec.name}/${index.name}`);
          if (!sameName) {
            if (existing.some((current) => keyEquals(current.key, index.key))) fail('INDEX_NAME_DRIFT', `${spec.name}/${index.name}`);
            const { name, key, ...options } = index;
            await database.getCollection(spec.name).createIndex(key, { name, ...options });
          }
        }
        await inspectCollection(database, spec);
        previous.set(spec.name, spec);
      }
      await history.insertOne({ _id: migration.id, version: migration.version, description: migration.description, checksum: migration.checksum, appliedAt: new Date() });
    }
    return await verifyAll(database, migrations);
  } finally {
    await history.updateOne({ _id: '__lock__', owner }, { $unset: { owner: '' }, $set: { leaseUntil: new Date() } });
  }
}

module.exports = { readMigrations, targetDatabase, migrationId, same, indexMatches, verifyAll, migrate };
