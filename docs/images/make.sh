#!/bin/sh
# Makes the two pictures of `esj view` the README shows, from an invoice of examples/.
#
#   ESJ_CHROME=/path/to/chrome docs/images/make.sh
#
# ESJ_CHROME names a Chrome or Chromium that runs headless. The jar is esj-cli/target/esj.jar
# (`mvn -B package -DskipTests`), or the one ESJ_JAR names. pngquant shrinks the pictures when
# it is on the PATH. Run it from the root of the repository. A headless browser draws no PDF
# viewer, so the frame of the PDF stays dark; ESJ_HEIGHT (default 640) sets how much of it shows.
#
#   view-valid.png  the standard example as a hybrid PDF: Valid e-invoice
#   view-fraud.png  the same invoice data in a PDF whose pages name an account in Lithuania,
#                   while the data names one in Germany: Possible fraud
set -eu

chrome=${ESJ_CHROME:?name a headless Chrome or Chromium in ESJ_CHROME}
jar=${ESJ_JAR:-esj-cli/target/esj.jar}
example=examples/standard-invoice.esj.json
images=docs/images
width=1180
height=${ESJ_HEIGHT:-640}

[ -f "$jar" ] || { echo "make.sh: no jar at $jar; build it with mvn -B package -DskipTests" >&2; exit 1; }
[ -f "$example" ] || { echo "make.sh: run it from the root of the repository" >&2; exit 1; }

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

esj() { java -jar "$jar" "$@"; }

# The valid invoice: drawn as a letter, its data attached as CII.
mkdir "$work/valid" "$work/fraud"
esj render "$example" --lang en --embed cii --out "$work/valid/invoice.pdf"

# The forged one: pages drawn from a copy with another account, the original data attached.
sed 's/"DE89370400440532013000"/"LT121000011101001000"/' "$example" > "$work/forged.esj.json"
grep -q LT121000011101001000 "$work/forged.esj.json" || { echo "make.sh: the example has no account DE89370400440532013000" >&2; exit 1; }
esj render "$work/forged.esj.json" --lang en --out "$work/pages.pdf"
esj embed "$work/pages.pdf" "$example" --out "$work/fraud/invoice.pdf"

shoot() { # <pdf> <picture>
  # view leaves with the exit code of the verdict; the page is written whatever it is.
  esj view "$1" --report --lang en --out "$work/$2.page" > /dev/null || true
  "$chrome" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 \
    --window-size="$width,$height" --virtual-time-budget=8000 --screenshot="$work/$2.png" \
    "file://$work/$2.page/index.html" > /dev/null 2>&1
  if command -v pngquant > /dev/null; then
    pngquant --force --quality 60-85 --output "$images/$2.png" "$work/$2.png"
  else
    cp "$work/$2.png" "$images/$2.png"
  fi
  echo "$images/$2.png: $(wc -c < "$images/$2.png") bytes"
}

shoot "$work/valid/invoice.pdf" view-valid
shoot "$work/fraud/invoice.pdf" view-fraud
