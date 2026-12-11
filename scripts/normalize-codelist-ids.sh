#!/usr/bin/env bash
# Run on the single VM checkout. Preview is the default; apply requires a saved plan.
set -Eeuo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
umask 077
action=${1:-preview}
case "$action" in
  preview) [[ $# -le 1 ]] || { echo "Bruk: bash scripts/normalize-codelist-ids.sh preview" >&2; exit 2; } ;;
  apply) [[ $# -eq 2 && -f $2 ]] || { echo "Bruk: bash scripts/normalize-codelist-ids.sh apply <preview.txt>" >&2; exit 2; } ;;
  *) echo "Bruk: bash scripts/normalize-codelist-ids.sh {preview|apply <preview.txt>}" >&2; exit 2 ;;
esac
[[ -f .env.vm ]] || { echo "Kjor fra den ferdig oppsatte VM-versjonen med .env.vm." >&2; exit 1; }
plan_hash=''
if [[ $action == apply ]]; then
  plan_hash=$(sed -n 's/^PLAN_HASH=//p' -- "$2")
  [[ $plan_hash =~ ^[a-f0-9]{32}$ ]] || { echo "Ugyldig planfil; lag en ny forhaandsvisning." >&2; exit 2; }
fi
command -v docker >/dev/null || { echo "Docker mangler." >&2; exit 1; }
docker_cmd=(docker)
if ! docker info >/dev/null 2>&1; then
  if (( EUID != 0 )) && command -v sudo >/dev/null; then docker_cmd=(sudo docker)
  else echo "Docker er utilgjengelig." >&2; exit 1
  fi
fi
compose=("${docker_cmd[@]}" compose --project-name behandlingskatalogen-vm --env-file .env.vm -f compose.vm.yaml)
[[ ! -f .vm-auth.compose.json ]] || compose+=(-f .vm-auth.compose.json)
"${compose[@]}" config --quiet
db() {
  "${compose[@]}" exec -T postgres sh -c 'exec "$@" -U "$POSTGRES_USER" -d "$POSTGRES_DB"' sh "$@"
}
mkdir -p .codelist-id-migration
run_dir=$(mktemp -d ".codelist-id-migration/$(date -u +%Y%m%dT%H%M%SZ)-XXXXXX")
echo "Rapporter og eventuell sikkerhetskopi: $run_dir"
if [[ $action == preview ]]; then
  db psql -X -v ON_ERROR_STOP=1 -v apply=false < scripts/sql/normalize-codelist-ids.sql | tee "$run_dir/preview.txt"
  echo "Les planen. Kjor deretter: bash scripts/normalize-codelist-ids.sh apply $run_dir/preview.txt"
  exit 0
fi

# Pause the services that were running, and resume those same services on success or failure.
running_text=$("${compose[@]}" ps --services --status running backend frontend)
running=()
if [[ -n $running_text ]]; then mapfile -t running <<< "$running_text"; fi
resume() {
  status=$?
  trap - EXIT
  if (( ${#running[@]} )); then
    if ! "${compose[@]}" up -d --no-deps "${running[@]}"; then
      echo "Kunne ikke starte applikasjonen igjen. Kontroller: npm run status" >&2
      status=1
    fi
  fi
  if (( status != 0 )); then
    echo "Operasjonen feilet. Behold rapport/sikkerhetskopi i $run_dir og kontroller resultatet foer ny kjoring." >&2
  fi
  exit "$status"
}
trap resume EXIT
if (( ${#running[@]} )); then "${compose[@]}" stop "${running[@]}"; fi
echo "Tar full databasesikkerhetskopi foer endring..."
db pg_dump -Fc > "$run_dir/before.dump"
[[ -s $run_dir/before.dump ]]
"${compose[@]}" exec -T postgres pg_restore --list < "$run_dir/before.dump" > /dev/null
cp -- "$2" "$run_dir/reviewed-plan.txt"
db psql -X -v ON_ERROR_STOP=1 -v apply=true -v "expected_plan_hash=$plan_hash" \
  < scripts/sql/normalize-codelist-ids.sql | tee "$run_dir/apply.txt"
echo "Ferdig. Ta vare paa $run_dir, inkludert ID-oversikt og before.dump."
