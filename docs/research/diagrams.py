"""Architecture and process diagrams (SVG) for the thesis and the paper."""
import os

FIGS = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'figs')
FONT = "font-family:'Segoe UI',Arial,sans-serif"
INK, INK2, LINE = '#191919', '#5c5c5c', '#7a7a7a'
FILL = {'app': '#e8f1fc', 'core': '#eef7ee', 'data': '#fdf1e7', 'inst': '#f3effc', 'file': '#ffffff', 'warn': '#fdecec'}
STROKE = {'app': '#257de0', 'core': '#2e8b3d', 'data': '#d9672a', 'inst': '#6a4ce2', 'file': '#7a7a7a', 'warn': '#c43c3d'}


def esc(s):
    return str(s).replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')


class D:
    def __init__(self, w, h):
        self.w, self.h, self.p = w, h, []

    def box(self, x, y, w, h, title, lines=(), kind='app', size=12, dashed=False):
        da = ' stroke-dasharray="5 4"' if dashed else ''
        self.p.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="7" fill="{FILL[kind]}" stroke="{STROKE[kind]}" stroke-width="1.4"{da}/>')
        n = 1 + len(lines)
        y0 = y + h / 2 - (n - 1) * 8 + 4
        self.p.append(f'<text x="{x + w / 2}" y="{y0}" text-anchor="middle" font-size="{size}" font-weight="600" fill="{INK}">{esc(title)}</text>')
        for i, t in enumerate(lines):
            self.p.append(f'<text x="{x + w / 2}" y="{y0 + 16 * (i + 1)}" text-anchor="middle" font-size="{size - 1.5}" fill="{INK2}">{esc(t)}</text>')

    def band(self, x, y, w, h, label, kind):
        self.p.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="10" fill="none" stroke="{STROKE[kind]}" stroke-width="1" stroke-dasharray="2 3"/>')
        self.p.append(f'<text x="{x + 10}" y="{y + 16}" font-size="11" font-weight="600" fill="{STROKE[kind]}">{esc(label)}</text>')

    def arrow(self, x1, y1, x2, y2, label=None, dx=0, dy=-6, color=LINE, dash=False):
        da = ' stroke-dasharray="5 4"' if dash else ''
        self.p.append(f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}" stroke="{color}" stroke-width="1.5" marker-end="url(#ah)"{da}/>')
        if label:
            self.p.append(f'<text x="{(x1 + x2) / 2 + dx}" y="{(y1 + y2) / 2 + dy}" text-anchor="middle" font-size="10.5" fill="{INK2}">{esc(label)}</text>')

    def path(self, d, label=None, lx=0, ly=0, dash=False):
        da = ' stroke-dasharray="5 4"' if dash else ''
        self.p.append(f'<path d="{d}" fill="none" stroke="{LINE}" stroke-width="1.5" marker-end="url(#ah)"{da}/>')
        if label:
            self.p.append(f'<text x="{lx}" y="{ly}" text-anchor="middle" font-size="10.5" fill="{INK2}">{esc(label)}</text>')

    def text(self, x, y, t, size=11, anchor='middle', color=INK2, weight='400'):
        self.p.append(f'<text x="{x}" y="{y}" text-anchor="{anchor}" font-size="{size}" font-weight="{weight}" fill="{color}">{esc(t)}</text>')

    def save(self, name):
        defs = ('<defs><marker id="ah" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">'
                f'<path d="M0,0 L10,5 L0,10 z" fill="{LINE}"/></marker></defs>')
        with open(os.path.join(FIGS, name), 'w', encoding='utf-8') as f:
            f.write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {self.w} {self.h}" width="{self.w}" height="{self.h}" style="{FONT}">'
                    + defs + ''.join(self.p) + '</svg>')


def architecture():
    d = D(760, 470)
    d.band(10, 10, 740, 112, 'Presentation: 16 activities built in code (no XML layouts), BaseActivity with tabs and bottom navigation', 'app')
    names = [('Home', 'greeting, carousel'), ('Knowledge', 'guides, library'), ('Forecast', 'stage, pest, water'),
             ('Questions', 'assistant, expert'), ('Measure', 'sensor, image'), ('My Farm / GIS', 'fields, diary, map'),
             ('Sensors', 'monitor, live link'), ('Data Exchange', 'import, backup')]
    for i, (n, s) in enumerate(names):
        d.box(22 + i * 91, 40, 84, 70, n, [s], 'app', size=10.5)
    d.band(10, 134, 740, 158, 'Domain and services (plain Java, unit-tested where Android-free)', 'core')
    svc = [('Agro', ['stage, FAO-56', 'pest rules']), ('ImageMeasure', ['colour indices', 'grains, area']), ('LocalAssistant', ['FTS4 retrieval', 'abstention']),
           ('SerialLink', ['Bluetooth SPP', 'USB CDC-ACM']), ('Geo', ['GeoJSON, frame', 'reprojection'])]
    for i, (n, l) in enumerate(svc):
        d.box(22 + i * 145, 162, 136, 56, n, l, 'core', size=11)
    sec = [('Crypto', ['ECDSA, ECIES', 'AES-GCM, PBKDF2']), ('Packages', ['verify, stage', 'apply, rollback']), ('Licensing', ['entitlements', 'clock check']),
           ('SecureStore', ['Keystore HMAC', 'clock seal']), ('Qr', ['encode L/M', 'clean decode'])]
    for i, (n, l) in enumerate(sec):
        d.box(22 + i * 145, 226, 136, 56, n, l, 'core', size=11)
    d.band(10, 304, 740, 92, 'Local storage (no network permission)', 'data')
    st = [('SQLite (30 tables)', ['fields ... readings', 'articles + FTS4']), ('App files', ['books, maps, models', 'photos, staging']),
          ('Restore points', ['last 8 snapshots', 'pre-import / pre-restore']), ('SharedPreferences', ['settings, IDs', 'sealed clock state'])]
    for i, (n, l) in enumerate(st):
        d.box(22 + i * 181, 330, 172, 56, n, l, 'data', size=11)
    d.band(10, 408, 740, 52, 'Outside the phone: files only (USB cable, SD card, local share) and optional field hardware', 'file')
    d.text(380, 448, '.hyfdata .hyfmap .hyfbook .hyfai .hyfupdate .hyfkeys .hyflicense/.bmp .hyfanswer  |  .hyfquery .hyfbackup .csv  |  Bluetooth / USB sensor nodes', 10.5)
    d.save('architecture.svg')


def exchange():
    d = D(760, 330)
    d.band(10, 10, 230, 310, 'Institute (offline workstation)', 'inst')
    d.box(26, 40, 198, 60, 'HyfSigner', ['sign packages, licences', 'answers, key lists'], 'inst')
    d.box(26, 120, 198, 60, 'Licence QR Generator', ['Swing GUI + exe launcher', '1-bit BMP, self-check'], 'inst')
    d.box(26, 200, 198, 60, 'Private keys', ['signing key (ECDSA P-256)', 'decryption key (ECDH)'], 'warn')
    d.text(125, 290, 'never leave the institute', 10.5)
    d.band(520, 10, 230, 310, 'Farmer phone (app)', 'app')
    d.box(536, 40, 198, 60, 'Verify', ['trusted key, revocation,', 'signature, type, hashes'], 'app')
    d.box(536, 120, 198, 60, 'Restore point + apply', ['one transaction,', 'conflicts kept for review'], 'app')
    d.box(536, 200, 198, 60, 'Seal question', ['ECIES to institute key', 'credit debited locally'], 'app')
    d.box(290, 40, 180, 50, 'signed files', ['.hyf*  /  licence .bmp'], 'file', dashed=True)
    d.box(290, 210, 180, 50, 'sealed files', ['.hyfquery'], 'file', dashed=True)
    d.arrow(224, 70, 288, 66)
    d.arrow(224, 150, 288, 78)
    d.arrow(470, 66, 534, 70)
    d.text(380, 30, 'carried by USB cable, SD card or local share', 10.5)
    d.arrow(636, 100, 636, 118)
    d.arrow(534, 230, 472, 234)
    d.arrow(288, 234, 226, 230)
    d.text(380, 280, 'an expert opens it with the decryption key', 10.5)
    d.text(380, 295, 'and returns a signed .hyfanswer file', 10.5)
    d.text(380, 140, 'no Internet on either side', 11, color=INK, weight='600')
    d.text(380, 158, 'trust comes from signatures,', 10.5)
    d.text(380, 172, 'not from the transport', 10.5)
    d.save('exchange.svg')


def verify_pipeline():
    steps = [('Parse envelope', 'format hyf-signed-1'), ('Find key', 'kid = SHA-256(SPKI)[0:16]'), ('Key revoked?', 'revocations table'),
             ('ECDSA verify', 'SHA256withECDSA, P-256'), ('Type bound?', 'payload.type = outer type'), ('Package revoked?', 'and not imported before'),
             ('Check files', 'SHA-256 + safe paths'), ('Restore point', 'snapshot, else abort'), ('Apply', 'single transaction'), ('Audit', 'log + result')]
    d = D(760, 250)
    w, h, gx = 132, 56, 18
    for i, (t, s) in enumerate(steps):
        r, c = divmod(i, 5)
        x = 16 + c * (w + gx) if r == 0 else 16 + (4 - c) * (w + gx)
        y = 20 + r * 130
        kind = 'warn' if t.endswith('?') else ('data' if t in ('Restore point', 'Apply') else 'app')
        d.box(x, y, w, h, t, [s], kind, size=11)
        if i < 4:
            d.arrow(x + w, y + h / 2, x + w + gx - 2, y + h / 2)
        elif i == 4:
            d.arrow(x + w / 2, y + h, x + w / 2, y + 128)
        elif i < 9:
            d.arrow(x, y + h / 2, x - gx + 2, y + h / 2)
    d.text(380, 118, 'any failed check rejects the whole file with a reason; nothing is written', 11, color='#c43c3d')
    d.save('verify_pipeline.svg')


def licence():
    d = D(760, 300)
    lanes = [('Phone', 90), ('Farmer / officer', 290), ('Institute', 520)]
    for name, x in lanes:
        d.text(x + 60, 20, name, 12, color=INK, weight='600')
        d.p.append(f'<line x1="{x + 60}" y1="30" x2="{x + 60}" y2="290" stroke="#d0d0d0" stroke-dasharray="3 4"/>')
    d.box(60, 40, 120, 46, 'Installation ID', ['random, 16 digits'], 'app', size=11)
    d.arrow(180, 63, 288, 63, 'QR or copy', dy=-6)
    d.box(290, 40, 120, 46, 'Request', ['ID + features'], 'file', size=11, dashed=True)
    d.arrow(410, 63, 518, 63)
    d.box(520, 40, 160, 46, 'Issue licence', ['serial, dates, ID-bound'], 'inst', size=11)
    d.arrow(600, 86, 600, 112)
    d.box(520, 114, 160, 46, 'Sign + encode', ['ECDSA envelope -> QR, ECC M'], 'inst', size=11)
    d.arrow(518, 137, 412, 137, '1-bit BMP (~40 KB)', dy=-6)
    d.box(290, 114, 120, 46, 'Licence image', ['or .hyflicense'], 'file', size=11, dashed=True)
    d.arrow(288, 137, 182, 137)
    d.box(40, 114, 160, 46, 'Decode + verify', ['RS check, signature, ID'], 'app', size=11)
    d.arrow(120, 160, 120, 186)
    d.box(40, 188, 160, 46, 'Store entitlement', ['trusted time moves forward'], 'app', size=11)
    d.arrow(120, 234, 120, 252)
    d.box(40, 254, 160, 40, 'Feature check', ['dates + revocation + clock seal'], 'core', size=10.5)
    d.save('licence.svg')


def restore():
    d = D(760, 210)
    steps = [('Validate', ['integrity_check,', 'schema 1..current']), ('Snapshot', ['pre_restore point', 'or abort']), ('Stop links', ['close sensor', 'connections']),
             ('Keep', ['licences, keys,', 'ledger, audit']), ('Swap file', ['close, replace,', 'reopen database']), ('Re-insert', ['kept rows; merge', 'revocations']),
             ('Reseal', ['clock state with', 'Keystore HMAC']), ('Prune', ['orphan books,', 'maps, models'])]
    w, gx = 82, 12
    for i, (t, l) in enumerate(steps):
        x = 10 + i * (w + gx)
        kind = 'warn' if i in (0, 1) else ('data' if i in (3, 5) else 'app')
        d.box(x, 40, w, 76, t, l, kind, size=10.5)
        if i < len(steps) - 1:
            d.arrow(x + w, 78, x + w + gx - 1, 78)
    d.text(380, 22, 'Restore from backup or roll back to a restore point', 12, color=INK, weight='600')
    d.text(380, 148, 'Farm data and imported content return to the earlier state. Security state (licences, trusted keys,', 11)
    d.text(380, 165, 'revocations, credit ledger, audit log) and device-bound settings stay as they are now, so a restore', 11)
    d.text(380, 182, 'cannot add keys or licences, undo a revocation, refund credit or trip the clock-tamper check.', 11)
    d.save('restore.svg')


def irrigation():
    d = D(760, 190)
    items = [('Hourly readings', ['last 7 days', 'temperature, rain']), ('Daily Tmax, Tmin', ['Tmean, rain', 'skip range < 0.5 C']),
             ('Hargreaves ET0', ['0.0023 (T+17.8)', '(Tmax-Tmin)^0.5 Ra']), ('x Kc(stage)', ['FAO-56 single', 'coefficient curve']),
             ('3-day need', ['ETc - 0.8 x', 'forecast rain']), ('Soil moisture', ['wet: -10 mm', 'dry: +15/+25 mm']), ('Advice', ['Low / Moderate / High', 'uncertainty 25-65 %'])]
    w, gx = 96, 12
    for i, (t, l) in enumerate(items):
        x = 10 + i * (w + gx)
        d.box(x, 30, w, 76, t, l, 'core' if i in (2, 3, 4, 5) else 'app', size=10.5)
        if i < len(items) - 1:
            d.arrow(x + w, 68, x + w + gx - 1, 68)
    d.text(380, 140, 'Ra: extraterrestrial radiation from latitude and day of year (FAO-56 eq. 21). Completeness weights:', 11)
    d.text(380, 157, 'temperature days 0.50, soil sensor 0.25, rain data 0.15, known latitude 0.10; uncertainty = 25 + 40 (1 - completeness) %.', 11)
    d.save('irrigation.svg')


if __name__ == '__main__':
    os.makedirs(FIGS, exist_ok=True)
    architecture(); exchange(); verify_pipeline(); licence(); restore(); irrigation()
    print('diagrams written')
