#!/bin/bash
#
# Fitness evaluation script for test t37.
# The fitness is the number of Cl and F atoms. During selected generations
# this script writes SET_PARAMETERS instructions into the interface folder,
# following the same strategy used by t27.
#


###############################################################################
#
# Parameters
#
###############################################################################

#Exit code for uncomplete evaluation of fitness
E_OPTERROR=0
# Exit code for fatal errors
E_FATAL=1


###############################################################################
###############################################################################
#
#                  No need to change things below this line
#
###############################################################################
###############################################################################

function addPropertyToSingleMolSDF() {
    propName=$1
    propValue=$2
    file=$3
    n=$(grep -n '$$$$' $file | cut -f1 -d:)
    n=$((n-=1))
    head -n "$n" $file > $file"_tmp"
    echo "> <$propName>" >> $file"_tmp"
    echo "$propValue" >> $file"_tmp"
    echo "" >> $file"_tmp"
    echo '$$$$' >> $file"_tmp"
    mv $file"_tmp" $file
}

#
# Main
#
if [ "$#" -lt 5 ]
then
    echo " "
    echo "Usage: `basename $0` required number of arguments not supplied"
    echo "5 parameters must be supplied (in this order):"
    echo " <inputFileName.sdf>  <outputFileName.sdf> <workingDirectory> <taskID> <UIDFile>"
    echo " "
    exit 1
fi

inpSDF=$1
outSDF=$2
wrkDir=$3
taskId=$4
UIDFILE=$5

molName=`basename $inpSDF _inp.sdf`

log=$wrkDir/$molName"_FProvider.log"
exec > $log
exec 2>&1

#
# FITNESS: # Cl and F atoms
#
ncl=$(grep -c " Cl " $inpSDF)
nf=$(grep -c " F " $inpSDF)
fitness=$((ncl + nf))

#
# Artifically slowing down the fitness evaluation.
# The run must last enough to give DENOPTIM the time to read the instructions
# from the interface folder and apply those changes.
#
sleep 0.25

# These generation labels must stay consistent with runt37.sh.
# Folder names are zero-padded because the run lasts 20 generations.
triggerMutation="Gen04"
triggerPopSize="Gen12"

mutationTaskFile="$wrkDir/../interface/set_mutation_task"
popSizeTaskFile="$wrkDir/../interface/set_popsize_task"
mutationParams="$(cd "$wrkDir/../.." && pwd)/update_mutation.par"

if [[ "$wrkDir" == *"$triggerMutation"* ]]
then
    echo "Triggering mutation-weight update from $mutationParams"
    echo "SET_PARAMETERS $mutationParams" > "$wrkDir/tmpInstruction"
    mv "$wrkDir/tmpInstruction" "$mutationTaskFile"
fi
if [[ "$wrkDir" == *"$triggerPopSize"* ]]
then
    echo "Triggering population-size update"
    echo "SET_PARAMETERS GA-POPULATIONSIZE=4" > "$wrkDir/tmpInstruction"
    mv "$wrkDir/tmpInstruction" "$popSizeTaskFile"
fi

if [[ ! $fitness =~ ^-?[0-9]+$ ]] ; then
    cp $inpSDF $outSDF
    addPropertyToSingleMolSDF "MOL_ERROR" "#Fitness: not an integer" $outSDF
    exit $E_FATAL
fi

cp $inpSDF $outSDF
addPropertyToSingleMolSDF "FITNESS" $fitness $outSDF

rm "$inpSDF"

echo "All done!"
exit 0
