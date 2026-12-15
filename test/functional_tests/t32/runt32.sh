#!/bin/bash

wrkDir=`pwd`
logFile="t32.log"
paramFile="t32.params"

function checkLog() {
    if ! grep -q 'Completed Mol2Graph' "$1"
    then
        echo " "
        echo "Test 't32' NOT PASSED (symptom: completion msg not found in $1)"
        return 1
    fi
    return 0
}

function checkMatchCount() {
    query=$1
    file=$2
    expected=$3
    n=0;n=$(grep -c "$query" "$file")
    if [ "$expected" -ne "$n" ]; then
        echo " "
        echo "Test 't32' NOT PASSED (symptom: found $n instead of $expected matches of $query in $file)"
        return 1
    fi
    return 0
}

function chopJsonContent() {
  file=$1
  indent="$2"
  startLines=($(grep -n "^$indent{" "$file"  | awk -F':' '{print $1}'))
  endLines=($(grep -n "^$indent}" "$file"  | awk -F':' '{print $1}'))
  if [ 3 -ne "${#startLines[@]}" ] && [ 3 -ne "${#endLines[@]}" ]; then
    echo " "
    echo "Test 't32' NOT PASSED (symptom: wrong match in json format of $file)"
    return -1
  fi
  for i in $(seq 0 $((${#startLines[@]} -1)) )
  do
    head -n ${endLines[$i]} "$file" | tail -n $((${endLines[$i]} - ${startLines[$i]})) > "${file}_$i"
  done
}

function scaffoldContainsElement() {
    element=$1
    file=$2
    return $(sed '/SCAFFOLD/q' "$file" | grep elSymbol | grep -q "$element")
}

paramFiles=($(ls t*.params))
nSubTests=${#paramFiles[@]}
for paramFile in "${paramFiles[@]}"
do
    i=${paramFile%.params}
    testName="$i"
    i=${testName##*-}
    "$javaDENOPTIM" -jar "$denoptimJar" -r M2G "$paramFile" > "$testName.log" 2>&1

    checkLog "$testName.log"

    outFile=$(grep -i '^M2G-OUTPUTGRAPHS=' "$paramFile" | head -n 1 | cut -d'=' -f2 | tr -d '[:space:]')
    if [ -z "$outFile" ]; then
        echo "Test 't32' NOT PASSED (symptom: M2G-OUTPUTGRAPHS not found in $paramFile)"
        exit -1
    fi

    if [ ! -f "$outFile" ]; then
        echo "Test 't32' NOT PASSED (symptom: file $outFile not found)"
        exit -1
    fi 

    if [ ! -f "expected_output/$outFile" ]; then
        echo "Test 't32' NOT PASSED (symptom: cannot find file with expected results expected_output/$outFile)"
        exit -1
    fi

    chkParams="check-$i.params"
    echo "GRAPHLISTS-INPUTGRAPHS-A=$outFile" > "$chkParams"
    echo "GRAPHLISTS-INPUTGRAPHS-B=expected_output/$outFile" >> "$chkParams"
    "$javaDENOPTIM" -jar "$denoptimJar" -r CLG "$chkParams" > "$testName.check.log" 2>&1

    if [ ! -f "$testName.check.log" ]; then
        echo "Test 't32' NOT PASSED (symptom: cannot find file with check results $testName.check.log)"
        exit -1
    fi

    if ! grep -q "Un-matched in list B (0)" "$testName.check.log"; then
        echo "Test 't32' NOT PASSED (symptom: results differ from expected results for $testName)"
        exit -1
    fi
done

echo "Test 't32' PASSED"
exit 0
