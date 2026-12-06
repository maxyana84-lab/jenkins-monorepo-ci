const { test, describe, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { createApp, validateUser } = require('../src/app');

describe('validateUser', () => {
  test('accepts a valid user', () => {
    assert.deepEqual(validateUser({ name: 'Ann', email: 'ann@example.com' }), []);
  });

  test('rejects a missing name and a bad email', () => {
    assert.deepEqual(validateUser({ email: 'nope' }), ['name is required', 'email is invalid']);
  });
});

describe('HTTP API', () => {
  let server;
  let base;

  before(async () => {
    server = createApp().listen(0);
    await new Promise((resolve) => server.once('listening', resolve));
    base = `http://127.0.0.1:${server.address().port}`;
  });

  after(() => server.close());

  test('GET /health returns ok', async () => {
    const res = await fetch(`${base}/health`);
    assert.equal(res.status, 200);
    assert.equal((await res.json()).status, 'ok');
  });

  test('POST /users creates a user and GET returns it', async () => {
    const res = await fetch(`${base}/users`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ name: 'Bob', email: 'bob@example.com' }),
    });
    assert.equal(res.status, 201);
    const created = await res.json();
    const got = await fetch(`${base}/users/${created.id}`);
    assert.equal((await got.json()).email, 'bob@example.com');
  });

  test('POST /users with bad data returns 400', async () => {
    const res = await fetch(`${base}/users`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ name: '' }),
    });
    assert.equal(res.status, 400);
  });

  test('GET unknown user returns 404', async () => {
    const res = await fetch(`${base}/users/9999`);
    assert.equal(res.status, 404);
  });
});
