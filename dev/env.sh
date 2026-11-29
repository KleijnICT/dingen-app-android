# Settings for the test scripts. Source it: . dev/env.sh
# A local test server only: the scripts refuse the hosted service.
export DINGEN_TEST_SERVER="${DINGEN_TEST_SERVER:-http://127.0.0.1:8181}"
export DINGEN_TEST_EMAIL="${DINGEN_TEST_EMAIL:-test@example.com}"
export DINGEN_TEST_PASSWORD="${DINGEN_TEST_PASSWORD:-testpass123}"
export PATH="$PATH:$HOME/Android/Sdk/platform-tools:$HOME/Android/Sdk/emulator"
case "$DINGEN_TEST_SERVER" in
  *dingen.app*) echo "refusing: $DINGEN_TEST_SERVER is not a local test server" >&2; return 1 2>/dev/null || exit 1 ;;
esac
