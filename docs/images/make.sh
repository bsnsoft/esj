#!/bin/sh
# Makes the pictures of `esj view` the pages show, from an invoice of examples/.
#
#   ESJ_CHROME=/path/to/chrome docs/images/make.sh
#
# ESJ_CHROME names Chrome for Testing or Chrome, which runs in the new headless mode and is driven
# over its DevTools protocol by node (22 or later, for its WebSocket). The jar is
# esj-cli/target/esj.jar (`mvn -B package -DskipTests`), or the one ESJ_JAR names. pngquant
# shrinks the pictures when it is on the PATH. Run it from the root of the repository. The
# pictures are taken of the finished page: after it has loaded, and after the PDF viewer in its
# frame has drawn the pages. ESJ_HEIGHT (default 700) sets how much of the page shows.
#
#   view-valid.png     the standard example as a hybrid PDF: Valid e-invoice
#   view-valid-de.png  the same page in German, for README.de.md
#   view-fraud.png     the same invoice data in a PDF whose pages name an account in Lithuania,
#                      while the data names one in Germany: Possible fraud
set -eu

chrome=${ESJ_CHROME:?name Chrome for Testing or Chrome in ESJ_CHROME}
jar=${ESJ_JAR:-esj-cli/target/esj.jar}
example=examples/standard-invoice.esj.json
images=docs/images
width=1180
height=${ESJ_HEIGHT:-700}

[ -f "$jar" ] || { echo "make.sh: no jar at $jar; build it with mvn -B package -DskipTests" >&2; exit 1; }
[ -f "$example" ] || { echo "make.sh: run it from the root of the repository" >&2; exit 1; }
command -v node > /dev/null || { echo "make.sh: node is not on the PATH" >&2; exit 1; }

work=$(mktemp -d)
trap 'rm -rf "${work:?}"' EXIT

esj() { java -jar "$jar" "$@"; }

# The valid invoice: drawn as a letter, its data attached as CII.
mkdir "$work/valid" "$work/valid-de" "$work/fraud" "$work/profile"
esj render "$example" --lang en --embed cii --out "$work/valid/invoice.pdf"
esj render "$example" --lang de --embed cii --out "$work/valid-de/rechnung.pdf"

# The forged one: pages drawn from a copy with another account, the original data attached.
sed 's/"DE89370400440532013000"/"LT121000011101001000"/' "$example" > "$work/forged.esj.json"
grep -q LT121000011101001000 "$work/forged.esj.json" || { echo "make.sh: the example has no account DE89370400440532013000" >&2; exit 1; }
esj render "$work/forged.esj.json" --lang en --out "$work/pages.pdf"
esj embed "$work/pages.pdf" "$example" --out "$work/fraud/invoice.pdf"

# view leaves with the exit code of the verdict; the page is written whatever it is.
esj view "$work/valid/invoice.pdf" --lang en --out "$work/view-valid.page" > /dev/null || true
esj view "$work/valid-de/rechnung.pdf" --lang de --out "$work/view-valid-de.page" > /dev/null || true
esj view "$work/fraud/invoice.pdf" --lang en --out "$work/view-fraud.page" > /dev/null || true

# One browser takes the pictures, over its DevTools protocol.
cat > "$work/shoot.mjs" <<'EOF'
import {spawn} from 'node:child_process';
import {writeFileSync} from 'node:fs';
const [chrome, profile, width, height, ...jobs] = process.argv.slice(2);
const port = 9300 + (process.pid % 500);
const browser = spawn(chrome, ['--headless=new', '--hide-scrollbars', '--no-first-run',
  '--remote-debugging-port=' + port, '--user-data-dir=' + profile, 'about:blank'],
  {stdio: 'ignore'});
const sleep = ms => new Promise(done => setTimeout(done, ms));
try {
  let targets = [];
  for (let i = 0; i < 100 && !targets.length; i++) {
    try {
      targets = (await (await fetch(`http://127.0.0.1:${port}/json/list`)).json())
        .filter(target => target.type === 'page');
    } catch { await sleep(100); }
  }
  if (!targets.length) throw new Error('the browser did not start');
  const socket = new WebSocket(targets[0].webSocketDebuggerUrl);
  await new Promise(done => socket.onopen = done);
  let id = 0;
  const waiting = new Map();
  socket.onmessage = message => {
    const data = JSON.parse(message.data);
    if (waiting.has(data.id)) { waiting.get(data.id)(data.result ?? data.error); waiting.delete(data.id); }
  };
  const send = (method, params = {}) => new Promise(done => {
    waiting.set(++id, done);
    socket.send(JSON.stringify({id, method, params}));
  });
  await send('Emulation.setDeviceMetricsOverride',
    {width: +width, height: +height, deviceScaleFactor: 1, mobile: false});
  for (const job of jobs) {
    const [page, picture] = job.split('|');
    await send('Page.navigate', {url: 'file://' + page});
    for (let i = 0; i < 100; i++) {
      const state = await send('Runtime.evaluate', {expression: 'document.readyState'});
      if (state?.result?.value === 'complete') break;
      await sleep(100);
    }
    // The frame of the PDF is complete when its viewer has drawn; that takes it a moment more.
    await sleep(2500);
    const shot = await send('Page.captureScreenshot', {format: 'png'});
    writeFileSync(picture, Buffer.from(shot.data, 'base64'));
  }
  socket.close();
} finally {
  browser.kill();
}
EOF
node "$work/shoot.mjs" "$chrome" "$work/profile" "$width" "$height" \
  "$work/view-valid.page/index.html|$work/view-valid.png" \
  "$work/view-valid-de.page/index.html|$work/view-valid-de.png" \
  "$work/view-fraud.page/index.html|$work/view-fraud.png"

for picture in view-valid view-valid-de view-fraud; do
  if command -v pngquant > /dev/null; then
    pngquant --force --quality 60-85 --output "$images/$picture.png" "$work/$picture.png"
  else
    cp "$work/$picture.png" "$images/$picture.png"
  fi
  echo "$images/$picture.png: $(wc -c < "$images/$picture.png") bytes"
done
