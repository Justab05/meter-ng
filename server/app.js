'use strict';

const express = require('express');
const helmet = require('helmet');
const rateLimit = require('express-rate-limit');

const { createPublicRoutes } = require('./routes/public');
const { createAdminRoutes } = require('./routes/admin');

function createApp({ config, db, clock, notifier, backups, logger = console }) {
  const app = express();
  app.set('trust proxy', config.trustProxy === 'false' ? false : Number(config.trustProxy) || 1);
  app.disable('x-powered-by');

  app.use(helmet());
  app.use(express.json({ limit: '16kb' }));

  app.use(
    rateLimit({
      windowMs: config.rateLimitWindowMs,
      limit: config.rateLimitMax,
      standardHeaders: 'draft-7',
      legacyHeaders: false,
      skip: (req) => req.path === '/health',
      message: { error: 'Too many requests', code: 'rate_limited' }
    })
  );

  app.use((req, res, next) => {
    const startedAt = Date.now();
    res.on('finish', () => {
      logger.log(
        `${req.method} ${req.path} ${res.statusCode} ${Date.now() - startedAt}ms ${req.ip || '-'}`
      );
    });
    next();
  });

  app.use('/', createPublicRoutes({ config, db, clock, notifier, backups, logger }));
  app.use('/admin', createAdminRoutes({ config, db, clock, notifier, backups, logger }));

  app.use((req, res) => {
    res.status(404).json({ error: 'Not found', code: 'not_found' });
  });

  app.use((err, req, res, next) => {
    if (res.headersSent) return next(err);
    let status = Number(err.status) || 500;
    let code = err.code || 'server_error';
    let message = err.message;

    if (err.type === 'entity.parse.failed') {
      status = 400;
      code = 'invalid_json';
      message = 'Request body is not valid JSON.';
    } else if (err.type === 'entity.too.large') {
      status = 413;
      code = 'body_too_large';
      message = 'Request body is too large.';
    }

    if (status >= 500) {
      logger.error(`[error] ${req.method} ${req.path}: ${err.stack || err.message}`);
      notifier
        .alert(`Meter NG server error ${req.method} ${req.path}: ${err.message}`.slice(0, 300))
        .catch(() => {});
      message = 'Internal server error';
    }
    res.status(status).json({ error: message, code });
  });

  return app;
}

module.exports = { createApp };
