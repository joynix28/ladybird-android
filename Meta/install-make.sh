#!/usr/bin/env bash

set -euo pipefail

version=4.4.1
prefix="${1:-/usr/local}"
sha256=dd16fb1d67bfab79a72f5e8390735c49e3e8e70b4945a15ab1f81ddb78658fb3
directory="$(mktemp -d)"
trap 'rm -rf "${directory}"' EXIT

cd "${directory}"
# NB: One of these is out of reach now and then. Whichever has it, the checksum says whether it is the right one.
for server in https://mirrors.kernel.org/gnu https://ftp.gnu.org/gnu https://ftpmirror.gnu.org; do
    if curl --fail --silent --show-error --location --connect-timeout 15 --retry 2 \
        --output make.tar.gz "${server}/make/make-${version}.tar.gz"; then
        break
    fi
done
echo "${sha256}  make.tar.gz" | sha256sum --check --quiet
tar -xzf make.tar.gz
cd "make-${version}"
./configure --prefix="${prefix}"
make -j2
make install
if [[ ! "${prefix}/bin/gmake" -ef "${prefix}/bin/make" ]]; then
    ln -sfT make "${prefix}/bin/gmake"
fi
