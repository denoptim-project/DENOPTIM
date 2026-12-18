/*
 *   DENOPTIM
 *   Copyright (C) 2022 Marco Foscato <marco.foscato@uib.no>
 *
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU Affero General Public License as published
 *   by the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *   This program is distributed in the hope that it will be useful,
 *   but WITHOUT ANY WARRANTY; without even the implied warranty of
 *   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *   GNU Affero General Public License for more details.
 *
 *   You should have received a copy of the GNU Affero General Public License
 *   along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package denoptim.fitness;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;

import org.openscience.cdk.IImplementationSpecification;
import org.openscience.cdk.qsar.DescriptorEngine;
import org.openscience.cdk.qsar.IAtomicDescriptor;
import org.openscience.cdk.qsar.IAtomPairDescriptor;
import org.openscience.cdk.qsar.IBondDescriptor;
import org.openscience.cdk.qsar.IDescriptor;
import org.openscience.cdk.qsar.IMolecularDescriptor;

import denoptim.exception.DENOPTIMException;

public class DescriptorUtils
{	
	/**
	 * List of descriptor names that are excluded from default import because
	 * they have been shown to contain bugs.
	 */
	private static List<String> rejectedDescriptors = Arrays.asList(
	        new String[]{"JPLogP"});

    /**
     * Descriptor interfaces CDK registers under {@code META-INF/services}.
     */
    private static final Class<?>[] DESCRIPTOR_SERVICES = new Class<?>[] {
            IMolecularDescriptor.class,
            IAtomicDescriptor.class,
            IBondDescriptor.class,
            IAtomPairDescriptor.class
    };
	
//------------------------------------------------------------------------------

    /**
     * Class names published through the CDK service files. DENOPTIM's own
     * descriptors are included when they are registered on one of those
     * interfaces.
     * @param denoptim {@code true} for DENOPTIM implementations, {@code false}
     * for the CDK implementations.
     */
    private static List<String> descriptorClassNames(boolean denoptim)
    {
        List<String> classNames = new ArrayList<String>();
        ClassLoader loader = DescriptorUtils.class.getClassLoader();
        for (Class<?> service : DESCRIPTOR_SERVICES)
        {
            for (IDescriptor descriptor : ServiceLoader.load(service.asSubclass(
                    IDescriptor.class), loader))
            {
                String className = descriptor.getClass().getName();
                boolean own = descriptor instanceof IDenoptimDescriptor;
                if (own != denoptim || classNames.contains(className))
                    continue;
                classNames.add(className);
            }
        }
        return classNames;
    }

//------------------------------------------------------------------------------
    
    public static List<String> getClassNamesToDenoptimDescriptors()
    {
        return descriptorClassNames(true);
    }
	
//------------------------------------------------------------------------------
	
	public static List<String> getClassNamesToCDKDescriptors()
	{
	    return descriptorClassNames(false);
	}
	
//------------------------------------------------------------------------------

	/**
	 * Makes an engine using CDK descriptors.
	 * @return an engine using CDK descriptors.
	 */
	public static DescriptorEngine getCDKDescriptorEngine()
	{
		return new DescriptorEngine(getClassNamesToCDKDescriptors(), null);
	}
	
//------------------------------------------------------------------------------

    /**
     * Searches for descriptor implementations in the CDK packages.
     * This method excludes descriptors
     * that have been listed in {@link #rejectedDescriptors}.
     * @param requiredDescriptors list of descriptor short names that we want
     * to obtain. All the rest will be ignored. This parameter can be null, in 
     * which case we'll return all the descriptors.
     * @return the list of descriptor information bundles.
     * @throws DENOPTIMException
     */
    public static List<DescriptorForFitness> findAllCDKDescriptors(
            Set<String> requiredDescriptors) throws DENOPTIMException
    {
        List<String> classNames = new ArrayList<String>();
        classNames.addAll(getClassNamesToCDKDescriptors());
        return findDescriptorImplementations(requiredDescriptors, classNames);
    }
	
//------------------------------------------------------------------------------

    /**
     * Searches for descriptor implementations in the DENOPTIM packages.
     * This method excludes descriptors
     * that have been listed in {@link #rejectedDescriptors}.
     * @param requiredDescriptors list of descriptor short names that we want
     * to obtain. All the rest will be ignored. This parameter can be null, in 
     * which case we'll return all the descriptors.
     * @return the list of descriptor information bundles.
     * @throws DENOPTIMException
     */
    public static List<DescriptorForFitness> findAllDENOPTIMDescriptors(
            Set<String> requiredDescriptors) throws DENOPTIMException
    {
        List<String> classNames = new ArrayList<String>();
        classNames.addAll(getClassNamesToDenoptimDescriptors());
        return findDescriptorImplementations(requiredDescriptors, classNames);
    }
//------------------------------------------------------------------------------

	/**
	 * Searches for descriptor implementations. Searches in both CDK and
	 * DENOPTIM packages.
	 * This method excludes descriptors
	 * that have been listed in {@link #rejectedDescriptors}.
	 * @param requiredDescriptors list of descriptor short names that we want
	 * to obtain. All the rest will be ignored. This parameter can be null, in 
	 * which case we'll return all the descriptors.
	 * @return the list of descriptor information bundles.
	 * @throws DENOPTIMException
	 */
	public static List<DescriptorForFitness> findAllDescriptorImplementations(
			Set<String> requiredDescriptors) throws DENOPTIMException
	{
		List<String> classNames = new ArrayList<String>();
		classNames.addAll(getClassNamesToCDKDescriptors());
        classNames.addAll(getClassNamesToDenoptimDescriptors());
        return findDescriptorImplementations(requiredDescriptors, classNames);
	}

//------------------------------------------------------------------------------

    /**
     * Searches for descriptor implementations. This method excludes descriptors
     * that have been listed in {@link #rejectedDescriptors}.
     * @param requiredDescriptors list of descriptor short names that we want
     * to obtain. All the rest will be ignored. This parameter can be null, in 
     * which case we'll return all the descriptors.
     * @param classNames the classnames of the implementations.
     * @return the list of descriptor information bundles.
     * @throws DENOPTIMException
     */
    public static List<DescriptorForFitness> findDescriptorImplementations(
            Set<String> requiredDescriptors, List<String> classNames) 
                    throws DENOPTIMException
    {	
		//We use the engine to get the instances of descriptors calculators
		DescriptorEngine engine = new DescriptorEngine(classNames, null);
		List<IDescriptor> iDescs =  engine.instantiateDescriptors(classNames);
        
		List<DescriptorForFitness> chosenOnes = 
				new ArrayList<DescriptorForFitness>();
		Set<String> chosenOnesShortNames = new TreeSet<String>();
		// NB: Descriptors names are supposed to be unique in CDK, but we check
		// for duplicates. This, in case of additional descriptors that do not
		// belong to CDK and are added to the list.
        Map<String,String> unq = new HashMap<String,String>();
		for (int i=0; i<classNames.size(); i++)
		{
			String className = classNames.get(i);
			String[] descrNames = iDescs.get(i).getDescriptorNames();
			String simpleName = iDescs.get(i).getClass().getSimpleName();
			
			if (descrNames != null)
			{
				for (int j=0; j<descrNames.length;j++)
				{   
					String descName = descrNames[j];
					
					if (unq.containsKey(descName))
					{
						String msg = "Descriptor '" + descName + "' in part of " 
								+ simpleName
								+ " but its name was already used in "
								+ unq.get(descName);
						throw new DENOPTIMException(msg);
					}
					unq.put(descName,simpleName);
					boolean isChosen = false;
					if (requiredDescriptors == null)
					{
						isChosen = true;
					} else {
						for (String requiredDescName : requiredDescriptors)
						{
							if (descName.equals(requiredDescName))
							{
								isChosen = true;
								break;
							}
						}
					}
					
					// We reject selected descriptor implementations that might
					// have shown to be unreliable
					for (String rejectedDescName : rejectedDescriptors)
					{
					    if (descName.equals(rejectedDescName))
                        {
                            isChosen = false;
                            break;
                        }
					}
					
					if (isChosen)
					{
						chosenOnesShortNames.add(simpleName);
						IDescriptor impl = iDescs.get(i);
						IImplementationSpecification implSpec = 
						        impl.getSpecification();
						DescriptorForFitness d = null;
						if (impl instanceof IDenoptimDescriptor)
						{
						    IDenoptimDescriptor dnpDescImpl = 
						            (IDenoptimDescriptor) impl;
						    d = new DescriptorForFitness(
	                                descName, className,impl, j,
	                                dnpDescImpl.getDictionaryClass(),
	                                dnpDescImpl.getDictionaryDefinition(),
	                                dnpDescImpl.getDictionaryTitle());
						} else {
						    d = new DescriptorForFitness(
								descName, className,impl, j,
								engine.getDictionaryClass(implSpec),
                                engine.getDictionaryDefinition(
                                        implSpec.getSpecificationReference()),
                                engine.getDictionaryTitle(
                                        implSpec.getSpecificationReference()));
						}
						chosenOnes.add(d);
					}
				}
			}
		}
		return chosenOnes;
	}
	
//------------------------------------------------------------------------------

}
