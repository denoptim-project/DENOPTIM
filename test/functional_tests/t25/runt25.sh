#!/bin/bash

wrkDir=`pwd`
logFile="t25.log"
paramFile="t25.params"

wdToDenoptim="$wrkDir/"
if [[ "$(uname)" == CYGWIN* ]] || [[ "$(uname)" == MINGW* ]] || [[ "$(uname)" == MSYS* ]]
then
    wdToDenoptim="$(cd "$wrkDir" ; pwd -W | sed 's/\//\\\\/g')\\\\"
fi

#Adjust path in scripts and parameter files
filesToModify=$(find . -type f | xargs grep -l "OTF")
for f in $filesToModify
do
    # Handle sedInPlace which may contain spaces (BSD sed: -i '')
    if [[ "$sedInPlace" == *"''"* ]]; then
        sed -i '' "s|OTF_WDIR\/|$wdToDenoptim|g" "$f"
        sed -i '' "s|OTF_WDIR|$wdToDenoptim|g" "$f"
        sed -i '' "s|OTF_PROCS|$DENOPTIMslaveCores|g" "$f"
    else
        sed $sedInPlace "s|OTF_WDIR\/|$wdToDenoptim|g" "$f"
        sed $sedInPlace "s|OTF_WDIR|$wdToDenoptim|g" "$f"
        sed $sedInPlace "s|OTF_PROCS|$DENOPTIMslaveCores|g" "$f"
    fi
done

# Same fitness and UID checks for a parameter-file run and a CLI-only run.
check_outcome() {
    local log="$1"
    local out="$2"
    local label="$3"
    if ! grep -q 'Completed FitnessRunner' "$log"
    then
        echo " "
        echo "Test 't25' NOT PASSED (symptom: completion msg not found, $label)"
        exit 1
    fi
    if [ ! -f "$out" ]
    then
        echo " "
        echo "Test 't25' NOT PASSED (symptom: $(basename "$out") file not found, $label)"
        exit 1
    fi
    if ! grep -q 'FITNESS' "$out"
    then
        echo " "
        echo "Test 't25' NOT PASSED (symptom: fitness tag not found, $label)"
        exit 1
    fi
    if ! grep -A 1 'FITNESS' "$out" | grep -q "^0\.921"
    then
        echo " "
        echo "Test 't25' NOT PASSED (symptom: wrong fitness value, $label)"
        exit 1
    fi
    if ! grep -A 1 '<UID>' "$out" | grep -q 'MyCustomUID with funny characters @ \*% &(]}'
    then
        echo " "
        echo "Test 't25' NOT PASSED (symptom: bad UID, $label)"
        exit 1
    fi
}

#Run it from the parameter file
exec 6>&1
exec > "$logFile"
exec 2>&1
"$javaDENOPTIM" -jar "$denoptimJar" -r FIT "$paramFile"
exec 1>&6 6>&-
check_outcome "$wrkDir/$logFile" "$wrkDir/t25_out.sdf" "parameter file"

#Same run from command-line keywords only. The output name differs so the
#parameter-file result is left in place.
cliLog="$wrkDir/t25-cli.log"
equation='${taniToGoal}'
descriptor="\${Variable.parametrized('taniToGoal','TanimotoSimilarity','PubchemFingerprinter, FILE:goal.sdf')}"
"$javaDENOPTIM" -jar "$denoptimJar" -r FIT \
    --FR-Input t25_in.sdf \
    --FR-Output t25_cli_out.sdf \
    --FP-Equation "$equation" \
    --FP-DescriptorSpecs "$descriptor" \
    --FP-No3dTreeModel \
    > "$cliLog" 2>&1
check_outcome "$cliLog" "$wrkDir/t25_cli_out.sdf" "command line"

echo "Test 't25' PASSED"
exit 0
