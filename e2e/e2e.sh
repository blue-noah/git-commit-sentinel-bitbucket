#!/usr/bin/env bash
# End-to-end checks against a running Bitbucket (started by e2e/run.sh). Pushes with whatever `git` is on PATH.
set -u
BB=${BB_URL:-http://localhost:7990}
SCM=${BB/:\/\//://admin:admin@}/scm
AUTH=admin:admin
PLUGIN=com.github.bluenoah.git-commit-sentinel-bitbucket
HOOK=$PLUGIN:git-commit-sentinel-bitbucket-hook
FILES_HOOK=$PLUGIN:git-commit-sentinel-bitbucket-files-hook
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT   # clones and generated files never outlive the run
FIXTURES=$(cd "$(dirname "$0")" && pwd)/fixtures.py
PASS=0; FAIL=0
RUN=$(date +%H%M%S); P=T$RUN; P2=U$RUN; P3=V$RUN   # fresh projects every run

ok()   { echo "PASS: $1"; PASS=$((PASS+1)); }
ko()   { echo "FAIL: $1"; FAIL=$((FAIL+1)); }
api()  { curl -s -u $AUTH -H 'Content-Type: application/json' "$@"; }

echo "== plugin state"
api "$BB/rest/plugins/1.0/$PLUGIN-key" | python3 -c 'import json,sys; d=json.load(sys.stdin); print("enabled:", d.get("enabled"), [(m["key"], m["enabled"]) for m in d.get("modules",[])])'

for p in $P $P2 $P3; do api -X POST "$BB/rest/api/1.0/projects" -d "{\"key\":\"$p\",\"name\":\"$p\"}" >/dev/null; done
for r in $P/demo $P/other $P2/free $P3/files $P3/mods $P3/root; do api -X POST "$BB/rest/api/1.0/projects/${r%/*}/repos" -d "{\"name\":\"${r#*/}\"}" >/dev/null; done

clone() {
  local dir=$WORK/${1//\//_}
  git clone -q "$SCM/$(echo $1 | tr A-Z a-z).git" "$dir" 2>/dev/null
  git -C "$dir" config user.email t@example.com; git -C "$dir" config user.name Tester
  git -C "$dir" commit -q --allow-empty -m "chore: init"
  git -C "$dir" push -q origin HEAD:main 2>/dev/null
  git -C "$dir" fetch -q origin
  echo "$dir"
}
push_msg() {
  git -C "$1" checkout -q -B "$2" origin/main
  # Unique body: two identical empty commits made in the same second would share a SHA, and the
  # second push would carry nothing new to the repository (so, correctly, nothing to check).
  git -C "$1" commit -q --allow-empty -m "$3" -m "e2e $2 $RANDOM$RANDOM"
  git -C "$1" push -f origin "HEAD:refs/heads/$2" 2>&1
}
expect() { # NAME WANT_EXIT(0|1) GREP_PATTERN OUTPUT EXIT
  local name=$1 want=$2 pat=$3 out=$4 code=$5
  [ "$code" -ne 0 ] && code=1
  if [ "$code" = "$want" ] && { [ -z "$pat" ] || grep -q -- "$pat" <<<"$out"; }; then ok "$name"; else ko "$name (exit=$code)"; echo "$out" | sed 's/^/    /'; fi
}

D=$(clone $P/demo); O=$(clone $P/other); F=$(clone $P2/free)

echo "== hook not enabled"
out=$(push_msg "$D" feature/a "wip: stuff"); expect "not enabled: anything goes" 0 "" "$out" $?

echo "== enabled on the project (built-in defaults), inherited by every repository"
api -X PUT "$BB/rest/api/1.0/projects/$P/settings/hooks/$HOOK/enabled" -d '{}' >/dev/null
out=$(push_msg "$D" feature/b "wip: stuff");       expect "error rejects push" 1 'error: \[type\]' "$out" $?
out=$(push_msg "$O" feature/b "wip: stuff");       expect "second repo inherits project hook" 1 'error: \[type\]' "$out" $?
out=$(push_msg "$D" feature/c "feat: add thing");  expect "valid message accepted" 0 "" "$out" $?
out=$(push_msg "$D" feature/d "fix: the bug.");    expect "warning shown, push accepted" 0 'warning: \[description-period\]' "$out" $?
out=$(push_msg "$D" bugfix/e "wip: stuff");        expect "non-feature branch ignored" 0 "" "$out" $?
out=$(push_msg "$F" feature/x "wip: stuff");       expect "other project unaffected" 0 "" "$out" $?
n=$(grep -c 'git-commit-sentinel-bitbucket: ' <<<"$(push_msg "$D" feature/once "fix: trailing.")")
[ "$n" = 2 ] && ok "each commit checked once" || ko "expected 2 sentinel lines, got $n"

echo "== merge commits are skipped"
git -C "$D" checkout -q -B side origin/main; git -C "$D" commit -q --allow-empty -m "chore: side"; git -C "$D" push -q origin side 2>/dev/null
git -C "$D" checkout -q -B feature/m origin/main; git -C "$D" commit -q --allow-empty -m "feat: m"
git -C "$D" merge -q --no-ff --no-edit side -m "Merge branch 'side' into feature/m"
out=$(git -C "$D" push -f origin HEAD:refs/heads/feature/m 2>&1); expect "merge commit skipped" 0 "" "$out" $?

echo "== project settings"
api -X PUT "$BB/rest/api/1.0/projects/$P/settings/hooks/$HOOK/settings" -d '{"types":"feat,task","rule-description-period":"error"}' >/dev/null
out=$(push_msg "$O" feature/f "task: do it");      expect "project custom types" 0 "" "$out" $?
out=$(push_msg "$O" feature/g "fix: x");           expect "project custom types reject others" 1 'error: \[type\]' "$out" $?
out=$(push_msg "$O" feature/h "feat: x.");         expect "project level escalated to error" 1 'error: \[description-period\]' "$out" $?

echo "== repository override"
api -X PUT "$BB/rest/api/1.0/projects/$P/repos/demo/settings/hooks/$HOOK/enabled" -d '{"branchPattern":"(feature|story)/.+","rule-type":"off"}' >/dev/null
out=$(push_msg "$D" feature/i "wip: stuff");       expect "repo override: type off" 0 "" "$out" $?
out=$(push_msg "$D" story/j "nope");               expect "repo override: custom pattern" 1 'error: \[format\]' "$out" $?
out=$(push_msg "$O" feature/k "wip: stuff");       expect "sibling repo keeps project settings" 1 'error: \[type\]' "$out" $?
api -X PUT "$BB/rest/api/1.0/projects/$P/repos/demo/settings/hooks/$HOOK/settings" -d '{"rule-header-length":"off"}' >/dev/null
out=$(push_msg "$D" feature/q "fix: allowed by built-in types"); expect "repo override does not inherit project fields (fix allowed)" 0 "" "$out" $?
api -X DELETE "$BB/rest/api/1.0/projects/$P/repos/demo/settings/hooks/$HOOK/enabled" >/dev/null
out=$(push_msg "$D" feature/l "wip: stuff");       expect "repo explicitly disabled" 0 "" "$out" $?
api -X DELETE "$BB/rest/api/1.0/projects/$P/repos/demo/settings/hooks/$HOOK" >/dev/null
out=$(push_msg "$D" feature/n "wip: stuff");       expect "repo back to inheriting the project" 1 'error: \[type\]' "$out" $?

echo "== bypass"
api -X PUT "$BB/rest/api/1.0/projects/$P/settings/hooks/$HOOK/settings" -d '{"bypassUsers":"ADMIN"}' >/dev/null
out=$(push_msg "$D" feature/o "nope");             expect "bypass user not checked" 0 'bypass' "$out" $?

echo "== settings validation (REST)"
body=$(api -w '\n%{http_code}' -X PUT "$BB/rest/api/1.0/projects/$P/settings/hooks/$HOOK/settings" -d '{"branchPattern":"feature/(","headerMaxLength":"x","rule-type":"fatal"}')
code=$(tail -1 <<<"$body")
[ "$code" = 400 ] && grep -q 'branchPattern' <<<"$body" && grep -q 'headerMaxLength' <<<"$body" && grep -q 'rule-type' <<<"$body" \
  && ok "invalid settings rejected (400, every field reported)" || { ko "invalid settings ($code)"; echo "$body" | head -5; }

echo "== files hook: enabled on its own project (built-in defaults)"
FR=$(clone $P3/files); MR=$(clone $P3/mods)
files_settings() { api -X PUT "$BB/rest/api/1.0/projects/$P3/settings/hooks/$FILES_HOOK/settings" -d "$1" >/dev/null; }
# push_files DIR BRANCH COMMAND...: new branch from main, COMMAND (run in DIR) makes the commits, push.
push_files() {
  local dir=$1 branch=$2; shift 2
  git -C "$dir" checkout -q -B "$branch" origin/main
  (cd "$dir" && "$@")
  git -C "$dir" push -f origin "HEAD:refs/heads/$branch" 2>&1
}
commit_file() { # PATH GENERATOR...: write the generator's output to PATH and commit it
  local path=$1; shift
  mkdir -p "$(dirname "$path")"; "$@" > "$path"
  git add -f "$path"; git commit -q -m "feat: add $path" -m "e2e $RANDOM$RANDOM"
}
text()    { echo "hello $RANDOM"; }
binary()  { python3 -c 'import os,sys; sys.stdout.buffer.write(b"\0"+os.urandom(int(sys.argv[1])))' "${1:-4096}"; }
png()     { python3 -c 'import os,sys; sys.stdout.buffer.write(b"\x89PNG\r\n\x1a\n\0\0\0\rIHDR"+os.urandom(512))'; }
zipfile() { python3 -c 'import io,sys,zipfile; b=io.BytesIO(); z=zipfile.ZipFile(b,"w"); z.writestr("a.txt","x"*100); z.close(); sys.stdout.buffer.write(b.getvalue())'; }
big_text(){ python3 -c 'import sys; sys.stdout.write(("a"*79+"\n")*(2*1024*1024//80+1))'; }
add_then_remove_env() { commit_file .env text; git rm -q .env; git commit -q -m "chore: remove .env"; }
two_commits() { commit_file a.txt text; commit_file b.txt text; }

out=$(push_files "$FR" feature/f0 commit_file .env text);   expect "files hook not enabled: anything goes" 0 "" "$out" $?
api -X PUT "$BB/rest/api/1.0/projects/$P3/settings/hooks/$FILES_HOOK/enabled" -d '{}' >/dev/null
out=$(push_files "$FR" feature/f1 commit_file .env text);   expect "secret rejected" 1 'error: \[secrets\] .env matches' "$out" $?
grep -q 'Remove them from the history' <<<"$out" && ok "rejection says to remove it from the history" || ko "no history advice"
out=$(push_files "$FR" feature/f2 add_then_remove_env);     expect "added then removed in the same push still rejected" 1 'error: \[secrets\]' "$out" $?
out=$(push_files "$FR" feature/f3 commit_file src/App.java text); expect "ordinary file accepted" 0 "" "$out" $?
out=$(push_files "$FR" feature/f4 commit_file .DS_Store text);    expect "operating system file rejected" 1 'error: \[os-files\] .DS_Store matches' "$out" $?
out=$(push_files "$FR" feature/f4b commit_file logs/app.log text); expect "local file warned, push accepted" 0 'warning: \[local-files\]' "$out" $?
out=$(push_files "$FR" feature/f5 commit_file lib/tool.bin binary); expect "binary that is not an image rejected" 1 'error: \[binary\]' "$out" $?
out=$(push_files "$FR" feature/f6 commit_file img/logo.png png);  expect "real image accepted" 0 "" "$out" $?
out=$(push_files "$FR" feature/f7 commit_file img/fake.png zipfile); expect "zip renamed to .png rejected" 1 'error: \[binary\]' "$out" $?
out=$(push_files "$FR" bugfix/f8 commit_file .env text);    expect "files: non-feature branch ignored" 0 "" "$out" $?

echo "== files hook: what a developer builds, downloads or produces (e2e/fixtures.py), all in one push"
# PATH KIND RULE: a file made by e2e/fixtures.py the way its tool writes it, and the rule that must reject it.
ARTIFACTS='
build/classes/com/example/App.class      class           build-output
libs/app-1.0.jar                         jar             artifacts
deploy/app.war                           war             artifacts
deploy/app.ear                           ear             artifacts
android/libs/ui-release.aar              aar             artifacts
android/app-release.apk                  apk             artifacts
ios/App.ipa                              ipa             artifacts
dist/app-1.0-py3-none-any.whl            wheel           artifacts
dist/app-1.0-py3.12.egg                  egg             artifacts
nuget/App.1.0.0.nupkg                    nupkg           artifacts
vendor/cache/rake-13.2.1.gem             gem             artifacts
app-1.0.0.tgz                            npm-package     artifacts
release-1.0.zip                          zip             artifacts
backup/db-2026-12-11.tar                 tar             artifacts
backup/db-2026-12-11.tar.gz              tar-gz          artifacts
backup/db-2026-12-11.tar.bz2             tar-bz2         artifacts
backup/db-2026-12-11.tar.xz              tar-xz          artifacts
backup/db-2026-12-11.tar.zst             zstd            artifacts
assets/fonts.7z                          7z              artifacts
assets/fonts.rar                         rar             artifacts
images/app-1.0.tar                       docker-image    artifacts
dist/app-1.0-1.x86_64.rpm                rpm             artifacts
dist/app_1.0_amd64.deb                   deb             artifacts
dist/App-1.0.msi                         msi             artifacts
dist/App-1.0.dmg                         dmg             artifacts
dist/app_1.0_amd64.snap                  snap            artifacts
dist/App-x86_64.AppImage                 appimage        artifacts
vm/ubuntu-24.04-server.iso               iso             artifacts
vm/raspios.img                           disk-image      artifacts
vm/disk1.vmdk                            vmdk            artifacts
vm/disk1.vdi                             vdi             artifacts
vm/disk1.vhd                             vhd             artifacts
vm/disk1.vhdx                            vhdx            artifacts
vm/disk1.qcow2                           qcow2           artifacts
vm/appliance.ova                         ova             artifacts
cmd/server/server                        go-binary       binary
bin/server-darwin-arm64                  macho           binary
bin/a.out                                elf             binary
bin/server.exe                           pe              build-output
bin/native.dll                           pe              build-output
bin/server.pdb                           pdb             build-output
build/main.o                             object          build-output
build/main.obj                           coff-object     build-output
build/libapp.a                           static-library  build-output
build/libapp.so                          shared-library  build-output
web/app.wasm                             wasm            build-output
app/__pycache__/main.cpython-312.pyc     pyc             build-output
app/main.pyc                             pyc             build-output
data/app.sqlite                          sqlite          binary
java_pid4242.hprof                       hprof           dumps
'
all_artifacts() {
  while read -r path kind _; do
    [ -n "$path" ] || continue
    mkdir -p "$(dirname "$path")"; python3 -I "$FIXTURES" "$kind" > "$path" && git add -f "$path" || exit 1
  done <<<"$ARTIFACTS"
  git commit -q -m "feat: add build results" -m "e2e $RANDOM$RANDOM"
}
out=$(push_files "$FR" feature/f30 all_artifacts); code=$?
[ "$code" != 0 ] && ok "push of build results rejected" || ko "push of build results accepted"
while read -r path kind rule; do
  [ -n "$path" ] || continue
  grep -qF "error: [$rule] $path " <<<"$out" && ok "$kind ($path) rejected by $rule" \
    || { ko "$kind ($path) not rejected by $rule"; grep -F "$path" <<<"$out"; }
done <<<"$ARTIFACTS"

echo "== files hook: settings"
files_settings '{"maxFileSize":"1"}'
out=$(push_files "$FR" feature/f9 commit_file docs/big.txt big_text); expect "file above max size rejected" 1 'error: \[file-size\] docs/big.txt is 2.1 MiB, above the limit of 1 MiB' "$out" $?
files_settings '{"allowedPatterns":"*.bin"}'
out=$(push_files "$FR" feature/f10 commit_file lib/tool.bin binary); expect "allowed pattern exempts a binary" 0 "" "$out" $?
files_settings '{"forbiddenPatterns":"*.sql"}'
out=$(push_files "$FR" feature/f11 commit_file db/dump.sql text); expect "forbidden pattern rejected by the custom rule" 1 'error: \[custom\] db/dump.sql matches "\*.sql"' "$out" $?
files_settings '{"bypassUsers":"admin"}'
out=$(push_files "$FR" feature/f12 commit_file .env text);  expect "files: bypass user not checked" 0 'file checks skipped for admin (bypass)' "$out" $?
files_settings '{"maxCommits":"1"}'
out=$(push_files "$FR" feature/f13 two_commits);            expect "past the limit, failing open: accepted with a warning" 0 'warning: files were not all checked' "$out" $?
files_settings '{"maxCommits":"1","onFailure":"closed"}'
out=$(push_files "$FR" feature/f14 two_commits);            expect "past the limit, failing closed: rejected" 1 'error: files were not all checked' "$out" $?
two_files() { mkdir -p two; text > two/a.txt; text > two/b.txt; git add two; git commit -q -m "feat: two files"; }
files_settings '{"maxFiles":"1"}'
out=$(push_files "$FR" feature/f19 two_files);              expect "past the file limit, failing open: accepted with a warning" 0 'warning: files were not all checked' "$out" $?

echo "== files hook: path variants"
files_settings '{}'
out=$(push_files "$FR" feature/f20 commit_file config/.ENV text);          expect "upper case name rejected" 1 'error: \[secrets\] config/.ENV' "$out" $?
out=$(push_files "$FR" feature/f21 commit_file "my keys/id_rsa" text);     expect "path with a space rejected" 1 'error: \[secrets\] my keys/id_rsa' "$out" $?
out=$(push_files "$FR" feature/f22 commit_file "chiavi è/id_rsa" text);    expect "non-ASCII path rejected" 1 'error: \[secrets\]' "$out" $?
env_symlink() { ln -s config.txt .env; git add .env; git commit -q -m "feat: env link"; }
out=$(push_files "$FR" feature/f23 env_symlink);            expect "symlink named .env rejected" 1 'error: \[secrets\] .env' "$out" $?
bin_symlink() { commit_file lib/tool.dat text; ln -s ../lib/tool.bin lib/link; git add lib/link; git commit -q -m "feat: link"; }
out=$(push_files "$FR" feature/f24 bin_symlink);            expect "symlink to a binary is not read as a binary" 0 "" "$out" $?
out=$(push_files "$FR" feature/f25 commit_file empty.dat true);            expect "empty file accepted" 0 "" "$out" $?

echo "== files hook: several branches in one push"
multi_push() { # DIR FIRST_BRANCH SECOND_BRANCH: .env on the first, an ordinary file on the second, one push
  git -C "$1" checkout -q -B "$2" origin/main; (cd "$1" && commit_file .env text)
  git -C "$1" checkout -q -B "$3" origin/main; (cd "$1" && commit_file ok.txt text)
  git -C "$1" push -f origin "$2:refs/heads/$2" "$3:refs/heads/$3" 2>&1
}
out=$(multi_push "$FR" feature/mb1 feature/mb2);  expect "a push of two branches with a secret on one is rejected" 1 'error: \[secrets\] .env' "$out" $?
[ -z "$(git -C "$FR" ls-remote origin refs/heads/feature/mb2)" ] && ok "the other branch of the rejected push is not created" || ko "feature/mb2 created by a rejected push"
out=$(multi_push "$FR" bugfix/mb3 feature/mb4);   expect "a secret on an unchecked branch of the same push is ignored" 0 "" "$out" $?

echo "== files hook: repository override"
api -X PUT "$BB/rest/api/1.0/projects/$P3/repos/files/settings/hooks/$FILES_HOOK/enabled" -d '{"rule-secrets":"warn"}' >/dev/null
out=$(push_files "$FR" feature/f26 commit_file .env text);  expect "repo override lowers secrets to a warning" 0 'warning: \[secrets\]' "$out" $?
out=$(push_files "$MR" feature/m5 commit_file other/.env text); expect "sibling repo keeps the project level" 1 'error: \[secrets\]' "$out" $?
api -X DELETE "$BB/rest/api/1.0/projects/$P3/repos/files/settings/hooks/$FILES_HOOK" >/dev/null
out=$(push_files "$FR" feature/f27 commit_file .env text);  expect "repo back to inheriting the project" 1 'error: \[secrets\]' "$out" $?

echo "== files hook: a commit that changes more files than Bitbucket lists (page.max.changes)"
many_files() { mkdir -p many; for i in $(seq 1 1500); do echo "$i" > "many/f$i.txt"; done; mkdir -p zz; echo x > zz/.env; git add -f many zz; git commit -q -m "feat: many files"; }
files_settings '{}'
out=$(push_files "$FR" feature/f17 many_files);   expect "a commit past what Bitbucket lists, failing open: accepted with a warning" 0 'more files than Bitbucket lists' "$out" $?
files_settings '{"onFailure":"closed"}'
out=$(push_files "$FR" feature/f18 many_files);   expect "a commit past what Bitbucket lists, failing closed: rejected" 1 'error: files were not all checked' "$out" $?

echo "== files hook: the time limit (maxSeconds)"
# 900 files, under every other limit, take a few seconds to read: past 1 second the rest, .env included, is unchecked.
slow_files() { mkdir -p slow; for i in $(seq 1 900); do echo "$i" > "slow/f$i.txt"; done; mkdir -p zz; echo x > zz/.env; git add -f slow zz; git commit -q -m "feat: slow files"; }
files_settings '{"maxSeconds":"1"}'
out=$(push_files "$FR" feature/f19 slow_files);   expect "past the time limit, failing open: accepted with a warning" 0 'warning: files were not all checked: the push goes past the limits of the check (500 commits, 5000 files, 1 seconds)' "$out" $?
files_settings '{}'
out=$(push_files "$FR" feature/f19b slow_files);  expect "the same push within the default time limit: rejected" 1 'error: \[secrets\] zz/.env' "$out" $?

echo "== files hook: a large binary, recognised by its first bytes"
files_settings '{"rule-file-size":"off"}'
out=$(push_files "$FR" feature/f16 commit_file lib/large.bin binary 20971520); expect "20 MiB binary rejected" 1 'error: \[binary\] lib/large.bin' "$out" $?

echo "== files hook: modifications and deletions"
files_settings '{}'
git -C "$MR" checkout -q main; (cd "$MR" && commit_file .env text && commit_file lib/old.bin binary && commit_file notes.txt text); git -C "$MR" push -q origin HEAD:main 2>/dev/null; git -C "$MR" fetch -q origin
edit_env()   { text >> .env; git commit -q -am "fix: edit env"; }
edit_bin()   { binary > lib/old.bin; git commit -q -am "fix: edit bin"; }
delete_env() { git rm -q .env; git commit -q -m "chore: remove env"; }
out=$(push_files "$MR" feature/m1 edit_env);   expect "editing a forbidden file only warns" 0 'warning: \[secrets\]' "$out" $?
out=$(push_files "$MR" feature/m2 edit_bin);   expect "editing a binary only warns" 0 'warning: \[binary\]' "$out" $?
out=$(push_files "$MR" feature/m3 delete_env); expect "deleting a forbidden file accepted silently" 0 "" "$out" $?
grep -q 'git-commit-sentinel-bitbucket' <<<"$out" && ko "deletion was reported" || ok "deletion not reported"
rename_to_env() { mkdir -p deploy; git mv notes.txt deploy/.env; git commit -q -m "chore: move notes"; }
out=$(push_files "$MR" feature/m4 rename_to_env); expect "a file renamed to .env rejected" 1 'error: \[secrets\] deploy/.env' "$out" $?
files_settings '{"modifiedFiles":"off"}'
out=$(push_files "$MR" feature/m6 edit_env);   expect "modifiedFiles off: editing a forbidden file is silent" 0 "" "$out" $?
grep -q 'git-commit-sentinel-bitbucket' <<<"$out" && ko "edit reported with modifiedFiles off" || ok "edit not reported with modifiedFiles off"
files_settings '{}'

echo "== files hook: the first commit of a new repository"
RR=$WORK/root; git init -q "$RR"; git -C "$RR" config user.email t@example.com; git -C "$RR" config user.name Tester
(cd "$RR" && commit_file .env text)
out=$(git -C "$RR" push "$SCM/$(echo $P3 | tr A-Z a-z)/root.git" HEAD:refs/heads/feature/root 2>&1); expect "root commit checked" 1 'error: \[secrets\]' "$out" $?

echo "== both hooks enabled"
api -X PUT "$BB/rest/api/1.0/projects/$P3/settings/hooks/$HOOK/enabled" -d '{}' >/dev/null
out=$(git -C "$FR" checkout -q -B feature/both origin/main; cd "$FR"; echo x > .env; git add -f .env; git commit -q -m "wip: stuff"; git push -f origin HEAD:refs/heads/feature/both 2>&1)
expect "both hooks report on the same push" 1 'error: \[type\]' "$out" $?
grep -q 'error: \[secrets\]' <<<"$out" && ok "files hook reports too" || ko "files hook silent with both enabled"

echo "== both hooks: commits made in Bitbucket's web editor"
# web_edit BRANCH PATH CONTENT MESSAGE: what the web editor sends to create a file; prints the answer, then its HTTP code.
web_edit() {
  curl -s -u $AUTH -X PUT "$BB/rest/api/1.0/projects/$P3/repos/files/browse/$2" --form-string "branch=$1" \
    --form-string "content=$3" --form-string "message=$4" -w '\nHTTP %{http_code}'
}
expect_http() { # NAME WANT_CODE GREP_PATTERN OUTPUT
  if grep -q "^HTTP $2\$" <<<"$4" && { [ -z "$3" ] || grep -q -- "$3" <<<"$4"; }; then ok "$1"; else ko "$1"; echo "$4" | sed 's/^/    /'; fi
}
for b in feature/web1 feature/web2 feature/web3 bugfix/web4; do git -C "$FR" push -q origin "origin/main:refs/heads/$b" 2>/dev/null; done
out=$(web_edit feature/web1 notes.txt "hello" "wip: stuff");     expect_http "web edit: message rejected, with its findings" 400 'error: \[type\]' "$out"
grep -q 'for example \\"fix: wrong total\\"' <<<"$out" && ok "web edit: the rejection says how to write the message" || ko "web edit: no advice in the rejection"
out=$(web_edit feature/web2 notes.txt "hello" "docs: add notes"); expect_http "web edit: valid message and file saved" 200 '"message":"docs: add notes"' "$out"
out=$(web_edit feature/web3 .env "PASSWORD=x" "feat: add env");  expect_http "web edit: secret rejected, with its findings" 400 'error: \[secrets\] .env matches' "$out"
grep -q 'The file was not saved' <<<"$out" && ok "web edit: the rejection says the file was not saved" || ko "web edit: no advice for the file"
out=$(web_edit bugfix/web4 .env "PASSWORD=x" "wip: stuff");      expect_http "web edit: branch not checked, saved" 200 "" "$out"

echo "== files hook: settings validation (REST)"
body=$(api -w '\n%{http_code}' -X PUT "$BB/rest/api/1.0/projects/$P3/settings/hooks/$FILES_HOOK/settings" -d '{"forbiddenPatterns":"[abc","maxFileSize":"x","modifiedFiles":"error","onFailure":"sometimes"}')
code=$(tail -1 <<<"$body")
[ "$code" = 400 ] && grep -q 'forbiddenPatterns' <<<"$body" && grep -q 'maxFileSize' <<<"$body" && grep -q 'modifiedFiles' <<<"$body" && grep -q 'onFailure' <<<"$body" \
  && ok "invalid files settings rejected (400, every field reported)" || { ko "invalid files settings ($code)"; echo "$body" | head -5; }
body=$(api -w '\n%{http_code}' -X PUT "$BB/rest/api/1.0/projects/$P3/settings/hooks/$HOOK/settings" -d '{"onFailure":"closed"}')
[ "$(tail -1 <<<"$body")" = 200 ] && ok "commit messages hook accepts onFailure" || { ko "onFailure on messages hook"; echo "$body" | head -5; }

echo
echo "PASSED $PASS, FAILED $FAIL"
[ "$FAIL" -eq 0 ]
