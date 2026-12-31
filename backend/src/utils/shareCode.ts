const SHARE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function randomFromAlphabet(length: number): string {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  let out = '';
  for (let i = 0; i < length; i++) {
    out += SHARE_ALPHABET[bytes[i] % SHARE_ALPHABET.length];
  }
  return out;
}

export function generateShareCode(): string {
  return randomFromAlphabet(6);
}

export function generateInviteCode(): string {
  return `CTD-${randomFromAlphabet(6)}`;
}

export function normalizeCode(raw: string): string {
  return raw.trim().toUpperCase();
}
