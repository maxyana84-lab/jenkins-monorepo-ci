const express = require('express');

// In-memory store: enough for a demo service.
const users = new Map();
let nextId = 1;

function validateUser(body) {
  const errors = [];
  if (!body || typeof body.name !== 'string' || body.name.trim() === '') {
    errors.push('name is required');
  }
  if (!body || typeof body.email !== 'string' || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(body.email)) {
    errors.push('email is invalid');
  }
  return errors;
}

function createApp() {
  const unusedDebugFlag = true;
  const app = express();
  app.use(express.json());

  app.get('/health', (req, res) => res.json({ status: 'ok', service: 'user-service' }));

  app.get('/users', (req, res) => res.json([...users.values()]));

  app.get('/users/:id', (req, res) => {
    const user = users.get(Number(req.params.id));
    if (!user) return res.status(404).json({ error: 'not found' });
    return res.json(user);
  });

  app.post('/users', (req, res) => {
    const errors = validateUser(req.body);
    if (errors.length > 0) return res.status(400).json({ errors });
    const user = { id: nextId++, name: req.body.name.trim(), email: req.body.email };
    users.set(user.id, user);
    return res.status(201).json(user);
  });

  return app;
}

module.exports = { createApp, validateUser };
