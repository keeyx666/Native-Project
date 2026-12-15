import { recordBackupStatus } from './backup-status-store.mjs';

const [type, status, ...messageParts] = process.argv.slice(2);
if (!type || !status || process.argv.length < 4) {
  process.stderr.write('Usage: node ops/record-backup-status.mjs <scheduler|verification|recovery> <running|success|failed|skipped> [message]\n');
  process.exit(2);
}
try {
  const event = await recordBackupStatus({ type, status, message: messageParts.join(' ') });
  process.stdout.write(`${JSON.stringify({ recorded: true, event })}\n`);
} catch (error) {
  process.stderr.write(`${error.message}\n`);
  process.exit(1);
}
