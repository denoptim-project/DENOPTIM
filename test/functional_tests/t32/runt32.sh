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

# First test
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-1.params" > "t32-1.log" 2>&1
if ! checkLog t32-1.log ; then exit -1 ; fi

if ! checkMatchCount graphId graphs-1.json 3 ; then exit -1 ; fi
if ! checkMatchCount vertexId graphs-1.json 22 ; then exit -1 ; fi
if ! checkMatchCount '"gRings": \[$' graphs-1.json 1 ; then exit -1 ; fi
if ! checkMatchCount '"gRings": \[\],$' graphs-1.json 2 ; then exit -1 ; fi

if ! chopJsonContent graphs-1.json "  "; then exit -1 ; fi
if scaffoldContainsElement W graphs-1.json_0 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-1.json_0)"
  exit -1
fi
if scaffoldContainsElement W graphs-1.json_1 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-1.json_1)"
  exit -1
fi
if scaffoldContainsElement W graphs-1.json_2 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-1.json_2)"
  exit -1
fi

# Second
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-2.params" > "t32-2.log" 2>&1
if ! checkLog t32-2.log ; then exit -1 ; fi

if ! checkMatchCount graphId graphs-2.sdf 3 ; then exit -1 ; fi
if ! checkMatchCount vertexId graphs-2.sdf 23 ; then exit -1 ; fi
if ! checkMatchCount '"gRings": \[$' graphs-2.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount '"gRings": \[\],$' graphs-2.sdf 2 ; then exit -1 ; fi

if ! chopJsonContent graphs-2.sdf "" ; then exit -1 ; fi
if ! scaffoldContainsElement W graphs-2.sdf_0 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-2.sdf_0)"
  exit -1
fi
if ! scaffoldContainsElement W graphs-2.sdf_1 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-2.sdf_1)"
  exit -1
fi
if ! scaffoldContainsElement W graphs-2.sdf_2 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-2.sdf_2)"
  exit -1
fi

# Third
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-3.params" > "t32-3.log" 2>&1
if ! checkLog t32-3.log ; then exit -1 ; fi

if ! checkMatchCount '"vertexType": "Template"' graphs-3.json 1 ; then exit -1 ; fi
if ! checkMatchCount '"isRCV": true,' graphs-3.json 2 ; then exit -1 ; fi


if ! chopJsonContent graphs-2.sdf "" ; then exit -1 ; fi
if ! scaffoldContainsElement W graphs-2.sdf_0 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-2.sdf_0)"
  exit -1
fi
if ! scaffoldContainsElement W graphs-2.sdf_1 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-2.sdf_1)"
  exit -1
fi
if ! scaffoldContainsElement W graphs-2.sdf_2 ; then
  echo "Test 't32' NOT PASSED (sympton: wrong scaffold in graphs-2.sdf_2)"
  exit -1
fi

# 4th: Single-graph vertex with expanded molecule
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-4.params" > "t32-4.log" 2>&1
if ! checkLog t32-4.log ; then exit -1 ; fi
if ! checkMatchCount '^ 20 20  0  0  0  0  0  0  0' graphs-4.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount '"vertexType": "MolecularFragment"' graphs-4.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount 'apClass' graphs-4.sdf 1 ; then exit -1 ; fi

# 5th: Single-graph vertex, single-atom
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-5.params" > "t32-5.log" 2>&1
if ! checkLog t32-5.log ; then exit -1 ; fi
if ! checkMatchCount '^  1  0  0  0  0  0  0  0  0' graphs-5.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount '"vertexType": "MolecularFragment"' graphs-5.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount 'apClass' graphs-5.sdf 1 ; then exit -1 ; fi

# 6th: reduced template matches multiple atoms
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-6.params" > "t32-6.log" 2>&1
if ! checkLog t32-6.log ; then exit -1 ; fi
if ! checkMatchCount '^ 53 56  0  0  0  0  0  0  0' graphs-6.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount '"vertexType": "MolecularFragment"' graphs-6.sdf 5 ; then exit -1 ; fi
if ! checkMatchCount 'apClass' graphs-6.sdf 8 ; then exit -1 ; fi

# 7th: graph with linearity-Du atoms 
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-7.params" > "t32-7.log" 2>&1
if ! checkLog t32-7.log ; then exit -1 ; fi
if ! checkMatchCount '^  3  2  0  0  0  0  0  0  0' graphs-7.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount '"vertexType": "MolecularFragment"' graphs-7.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount 'apClass' graphs-7.sdf 1 ; then exit -1 ; fi

# 8th: graph with multiple linearity-Du atoms
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-8.params" > "t32-8.log" 2>&1
if ! checkLog t32-8.log ; then exit -1 ; fi
if ! checkMatchCount '^ 30 31  0  0  0  0  0  0  0' graphs-8.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount '"vertexType": "MolecularFragment"' graphs-8.sdf 4 ; then exit -1 ; fi
if ! checkMatchCount 'apClass' graphs-8.sdf 6 ; then exit -1 ; fi

# 9th: graph with linearity-Du atoms and need for bond buffer > 0
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-9.params" > "t32-9.log" 2>&1
if ! checkLog t32-9.log ; then exit -1 ; fi
if ! checkMatchCount '^ 38 40  0  0  0  0  0  0  0' graphs-9.sdf 1 ; then exit -1 ; fi
if ! checkMatchCount '"vertexType": "MolecularFragment"' graphs-9.sdf 5 ; then exit -1 ; fi
if ! checkMatchCount 'apClass' graphs-9.sdf 8 ; then exit -1 ; fi

# 10th: templae graphs contains Templates (graph nesting) and nested SCAFFOLD 
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-10.params" > "t32-10.log" 2>&1
if ! checkLog t32-10.log ; then exit -1 ; fi
#if ! checkMatchCount '^ 38 40  0  0  0  0  0  0  0' graphs-10.sdf 1 ; then exit -1 ; fi
#if ! checkMatchCount '"vertexType": "MolecularFragment"' graphs-10.sdf 5 ; then exit -1 ; fi
#if ! checkMatchCount 'apClass' graphs-10.sdf 8 ; then exit -1 ; fi

# 11th: templae graphs contains Templates and does nto define SCAFFOLD
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G "t32-11.params" > "t32-11.log" 2>&1
if ! checkLog t32-11.log ; then exit -1 ; fi
#if ! checkMatchCount '^ 38 40  0  0  0  0  0  0  0' graphs-11.sdf 1 ; then exit -1 ; fi
#if ! checkMatchCount '"vertexType": "MolecularFragment"' graphs-11.sdf 5 ; then exit -1 ; fi
#if ! checkMatchCount 'apClass' graphs-11.sdf 8 ; then exit -1 ; fi

echo "Test 't32' PASSED"
exit 0
