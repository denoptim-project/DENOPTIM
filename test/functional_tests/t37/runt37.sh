#!/bin/bash

# Script that runs a GA experiment whose fitness provider writes live
# SET_PARAMETERS instructions into the interface folder. The run starts with
# construction-only generation and population size 8. During generation 4 the
# mutation weight is raised, and during generation 12 the population size is
# reduced to 4. The checks below look at candidate provenance and generation
# summaries to confirm that those instructions took effect. Several generations
# after each instruction are left unchecked: the watcher may deliver an
# instruction after the generation that wrote it has already started producing
# candidates.

wrkDir=`pwd`
logFile="t37.log"
paramFile="t37.params"

if [[ "$(uname)" == CYGWIN* ]] || [[ "$(uname)" == MINGW* ]] || [[ "$(uname)" == MSYS* ]]
then
    echo "Test SKIPPED on Windows"
    exit 0
fi

mv data/* "$wrkDir"
rm -rf data

#Adjust path in scripts and parameter files
filesToModify=$(find . -type f | xargs grep -l "OTF")
for f in $filesToModify
do
    if [[ "$sedInPlace" == *"''"* ]]; then
        sed -i '' "s|OTF_WDIR|$wrkDir|g" "$f"
        sed -i '' "s|OTF_PROCS|$DENOPTIMslaveCores|g" "$f"
    else
        sed $sedInPlace "s|OTF_WDIR|$wrkDir|g" "$f"
        sed $sedInPlace "s|OTF_PROCS|$DENOPTIMslaveCores|g" "$f"
    fi
done

#Run it
exec 6>&1
exec > "$logFile"
exec 2>&1
"$javaDENOPTIM" -jar "$denoptimJar" -r GA "$paramFile"
exec 1>&6 6>&-

#Check outcome
# NB: these generation numbers must stay consistent with the fitness provider.
fail() {
    echo " "
    echo "Test 't37' NOT PASSED (symptom: $1)"
    exit 1
}

genName() {
    printf 'Gen%02d' "$1"
}

runFolder=$(basename $(ls -lrtd "$wrkDir"/RUN*/ | tail -n 1 | awk '{print $NF}'))
runLog="$wrkDir/$runFolder.log"
runDir="$wrkDir/$runFolder"

if [ ! -f "$runLog" ]
then
    fail "GA log not found"
fi

if ! grep -q 'DENOPTIM EA run completed' "$runLog"
then
    fail "completion msg not found"
fi

if ! grep -q "SET_PARAMETERS applied GA-MUTATIONWEIGHT" "$runLog"
then
    fail "log reports no mutation-weight update"
fi
if ! grep -q "SET_PARAMETERS applied GA-CONSTRUCTIONWEIGHT" "$runLog"
then
    fail "log reports no construction-weight update"
fi
if ! grep -q "SET_PARAMETERS applied GA-POPULATIONSIZE" "$runLog"
then
    fail "log reports no population-size update"
fi

popSizeOf() {
    local genFile="$1"
    awk '/^SIZE:/{print $2}' "$genFile"
}

hasProvenance() {
    local genDir="$1"
    local source="$2"
    grep -q "\"source\":\"$source\"" "$genDir"/*_out.sdf
}

requireGenDir() {
    local gen="$1"
    if [ ! -d "$runDir/$gen" ]
    then
        fail "folder $gen not found"
    fi
}

# Before the mutation-weight instruction, offspring must come from construction.
for i in 0 1 2 3
do
    gen=$(genName "$i")
    requireGenDir "$gen"
    if hasProvenance "$runDir/$gen" "MUTATION"
    then
        fail "$gen contains a mutated candidate before the mutation-weight update"
    fi
    if ! hasProvenance "$runDir/$gen" "CONSTRUCTION"
    then
        fail "$gen contains no constructed candidate"
    fi
    size=$(popSizeOf "$runDir/$gen/$gen.txt")
    if [ "$size" != "8" ]
    then
        fail "$gen has population size $size, expected 8"
    fi
done

# The mutation-weight instruction is written during Gen04. Gen05-Gen08 are the
# transitional buffer. From Gen09 the population must already contain mutations
# and must still have size 8, because the population-size instruction is later.
for i in 9 10 11
do
    gen=$(genName "$i")
    requireGenDir "$gen"
    if ! hasProvenance "$runDir/$gen" "MUTATION"
    then
        fail "$gen contains no mutated candidate after the mutation-weight update"
    fi
    size=$(popSizeOf "$runDir/$gen/$gen.txt")
    if [ "$size" != "8" ]
    then
        fail "$gen has population size $size, expected 8"
    fi
done

# The population-size instruction is written during Gen12. Gen13-Gen16 are the
# transitional buffer. From Gen17 the reported population must have size 4.
for i in 17 18 19 20
do
    gen=$(genName "$i")
    requireGenDir "$gen"
    size=$(popSizeOf "$runDir/$gen/$gen.txt")
    if [ "$size" != "4" ]
    then
        fail "$gen has population size $size, expected 4"
    fi
    if ! hasProvenance "$runDir/$gen" "MUTATION"
    then
        fail "$gen contains no mutated candidate after the mutation-weight update"
    fi
done

echo "Test 't37' PASSED"
exit 0
