#!/bin/bash
#
# This script is meant to be executed by runTests.sh.
# Usually, you should not run this script yourself.
#
# Collective check that a run given only with --KEYWORD arguments behaves
# as the same run given with a parameter file. Each subtest repeats one
# task from an earlier functional test:
#   t36-1  crossover
#   t36-2  graph editing with symmetry
#   t36-3  graph isomorphism
#   t36-4  mutation of a ring vertex
#   t36-5  graph editing of a scaffold
#   t36-6  molecule-to-graph conversion
# Where the task writes graphs, the expected graph is kept under
# expected_output/ and denoptim compares it with the result.
#

wrkDir=`pwd`

wdToDenoptim="$wrkDir/"
if [[ "$(uname)" == CYGWIN* ]] || [[ "$(uname)" == MINGW* ]] || [[ "$(uname)" == MSYS* ]]
then
    wdToDenoptim="$(cd "$wrkDir" ; pwd -W | sed 's/\//\\\\/g')\\\\"
fi

mv data/* "$wrkDir"
rm -rf data

# Path of a file that was moved from data/ into the working directory.
p() {
    printf '%s%s' "$wdToDenoptim" "$1"
}

fail() {
    echo " "
    echo "Test 't36' NOT PASSED (symptom: $1)"
    exit 1
}

require_completed() {
    local log="$1"
    local message="$2"
    local step="$3"
    if ! grep -q "$message" "$log"
    then
        fail "completion msg not found for t36-$step"
    fi
}

# denoptim -r CLG on the result and the saved expected graph.
compare_graphs() {
    local step="$1"
    local actual="$2"
    local expected="$3"
    shift 3
    local log="t36-$step.check.log"
    if [ ! -f "$actual" ]
    then
        fail "result file not found for t36-$step ($actual)"
    fi
    if [ ! -f "$expected" ]
    then
        fail "expected graph not found for t36-$step ($expected)"
    fi
    "$javaDENOPTIM" -jar "$denoptimJar" -r CLG \
        --GRAPHLISTS-INPUTGRAPHS-A "$actual" \
        --GRAPHLISTS-INPUTGRAPHS-B "$expected" \
        "$@" > "$log" 2>&1
    if ! grep -Eq "#Matches in list A: [1-9][0-9]*/[1-9]" "$log" \
        || ! grep -q "Un-matched in list A (0)" "$log" \
        || ! grep -q "Un-matched in list B (0)" "$log"
    then
        fail "t36-$step result differs from the expected graph"
    fi
}

#------------------------------------------------------------------------------
# t36-1: crossover
#------------------------------------------------------------------------------
"$javaDENOPTIM" -jar "$denoptimJar" -r GO \
    --GENOPS-inpFileMale "$(p t36-1_male.sdf)" \
    --GENOPS-inpFileFemale "$(p t36-1_female.sdf)" \
    --GENOPS-outFileMale "$(p t36-1_male_out.sdf)" \
    --GENOPS-outFileFemale "$(p t36-1_female_out.sdf)" \
    --GENOPS-VERTEXMALE 5 \
    --GENOPS-VERTEXFEMALE 5 \
    --FS-scaffoldLibFile "$(p t36-1_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-1_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-1_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-1_CPMap.par)" \
    --GA-randomSeed 8572368003836 \
    > t36-1.log 2>&1
require_completed t36-1.log "Completed GeneOpsRunner" 1
compare_graphs 1-male \
    "$(p t36-1_male_out.sdf)" \
    "$(p expected_output/t36-1_male.sdf)" \
    --FS-scaffoldLibFile "$(p t36-1_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-1_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-1_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-1_CPMap.par)"
compare_graphs 1-female \
    "$(p t36-1_female_out.sdf)" \
    "$(p expected_output/t36-1_female.sdf)" \
    --FS-scaffoldLibFile "$(p t36-1_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-1_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-1_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-1_CPMap.par)"

#------------------------------------------------------------------------------
# t36-2: graph editing
#------------------------------------------------------------------------------
"$javaDENOPTIM" -jar "$denoptimJar" -r GE \
    --GRAPHEDIT-INPUTGRAPHS "$(p t36-2_inGraphs.sdf)" \
    --GRAPHEDIT-GRAPHSEDITSFILE "$(p t36-2_editingTasks)" \
    --GRAPHEDIT-OUTPUTGRAPHS "$(p t36-2_out.sdf)" \
    --GRAPHEDIT-OUTPUTGRAPHSFORMAT SDF \
    --GRAPHEDIT-ENFORCESYMMETRY yes \
    --FS-scaffoldLibFile "$(p t36-2_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-2_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-2_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-2_CPMap.par)" \
    > t36-2.log 2>&1
require_completed t36-2.log "Completed GraphEditor" 2
compare_graphs 2 \
    "$(p t36-2_out.sdf)" \
    "$(p expected_output/t36-2_out.sdf)" \
    --FS-scaffoldLibFile "$(p t36-2_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-2_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-2_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-2_CPMap.par)"

#------------------------------------------------------------------------------
# t36-3: isomorphism. The task itself is denoptim comparing the two graphs.
#------------------------------------------------------------------------------
"$javaDENOPTIM" -jar "$denoptimJar" -r GI \
    --ISOMORPHISM-INPGRAPHA "$(p t36-3_graphA.sdf)" \
    --ISOMORPHISM-INPGRAPHB "$(p t36-3_graphB.sdf)" \
    --FS-scaffoldLibFile "$(p t36-3_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-3_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-3_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-3_CPMap.par)" \
    --FS-rcCompMatrixFile "$(p t36-3_RC-CPMap.par)" \
    --FS-RotBondsDefFile "$(p t36-3_rotatableBonds)" \
    > t36-3.log 2>&1
require_completed t36-3.log "Completed Isomorphism" 3
if ! grep -q "Graphs are DENOPTIM-isomorphic!" t36-3.log
then
    fail "t36-3 graphs were not found isomorphic"
fi
compare_graphs 3 \
    "$(p t36-3_graphA.sdf)" \
    "$(p expected_output/t36-3_graphB.sdf)" \
    --FS-scaffoldLibFile "$(p t36-3_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-3_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-3_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-3_CPMap.par)" \
    --FS-rcCompMatrixFile "$(p t36-3_RC-CPMap.par)" \
    --FS-RotBondsDefFile "$(p t36-3_rotatableBonds)"

#------------------------------------------------------------------------------
# t36-4: mutation
# The link chosen by CHANGELINK is random. A fixed seed keeps the graph
# identical to expected_output/t36-4_graph.sdf.
#------------------------------------------------------------------------------
"$javaDENOPTIM" -jar "$denoptimJar" -r GO \
    --GENOPS-OP MUTATION \
    --GENOPS-inpFile "$(p t36-4_graph.sdf)" \
    --GENOPS-outFile "$(p t36-4_out.sdf)" \
    --GENOPS-MutationTarget 13 \
    --GENOPS-MutationType CHANGELINK \
    --GENOPS-NewVertexMolIdx 9 \
    --GA-randomSeed 2602 \
    --FS-scaffoldLibFile "$(p t36-4_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-4_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-4_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-4_CPMap.par)" \
    --FS-rcCompMatrixFile "$(p t36-4_RC-CPMap.par)" \
    --FS-RotBondsDefFile "$(p t36-4_rotatableBonds)" \
    > t36-4.log 2>&1
require_completed t36-4.log "Completed GeneOpsRunner" 4
compare_graphs 4 \
    "$(p t36-4_out.sdf)" \
    "$(p expected_output/t36-4_graph.sdf)" \
    --FS-scaffoldLibFile "$(p t36-4_lib_scaff.sdf)" \
    --FS-fragmentLibFile "$(p t36-4_lib_frags.sdf)" \
    --FS-cappingFragmentLibFile "$(p t36-4_lib_cap.sdf)" \
    --FS-compMatrixFile "$(p t36-4_CPMap.par)" \
    --FS-rcCompMatrixFile "$(p t36-4_RC-CPMap.par)" \
    --FS-RotBondsDefFile "$(p t36-4_rotatableBonds)"

#------------------------------------------------------------------------------
# t36-5: graph editing
#------------------------------------------------------------------------------
"$javaDENOPTIM" -jar "$denoptimJar" -r GE \
    --GRAPHEDIT-INPUTGRAPHS "$(p t36-5_inGraphs.sdf)" \
    --GRAPHEDIT-GRAPHSEDITSFILE "$(p t36-5_editingTasks)" \
    --GRAPHEDIT-OUTPUTGRAPHS "$(p t36-5_out.sdf)" \
    --FS-scaffoldLibFile "$(p t36-5_lib_scaff.sdf)" \
    > t36-5.log 2>&1
require_completed t36-5.log "Completed GraphEditor" 5
compare_graphs 5 \
    "$(p t36-5_out.sdf)" \
    "$(p expected_output/t36-5_out.sdf)" \
    --FS-scaffoldLibFile "$(p t36-5_lib_scaff.sdf)"

#------------------------------------------------------------------------------
# t36-6: molecule to graph
#------------------------------------------------------------------------------
"$javaDENOPTIM" -jar "$denoptimJar" -r M2G \
    --M2G-INPUTFILE "$(p t36-6_mol.sdf)" \
    --M2G-OUTPUTGRAPHS "$(p t36-6_out.sdf)" \
    --FRG-VERBOSITY 1 \
    --FRG-FragmentationTemplate "$(p t36-6_template.json)" \
    > t36-6.log 2>&1
require_completed t36-6.log "Completed Mol2Graph" 6
compare_graphs 6 \
    "$(p t36-6_out.sdf)" \
    "$(p expected_output/t36-6_graphs.sdf)"

echo "Test 't36' PASSED"
exit 0
