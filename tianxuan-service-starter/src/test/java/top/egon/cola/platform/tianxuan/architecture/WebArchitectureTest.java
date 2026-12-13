package top.egon.cola.platform.tianxuan.architecture;

import com.baomidou.mybatisplus.annotation.TableName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ClassUtils;
import top.egon.cola.component.common.mybatis.extension.EgonColaMapper;
import top.egon.cola.component.common.mybatis.extension.EgonColaRepository;
import top.egon.cola.component.common.mybatis.model.EgonModel;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the compiled persistence classes and their ownership in the Web template. */
class WebArchitectureTest {

    @Test
    void usesCommonPersistenceContractsInInfrastructure() throws Exception {
        List<Class<?>> classes = infrastructureClasses();
        assertThat(typesNamed(classes, "PO")).hasSize(1).allSatisfy(type -> {
            assertThat(EgonModel.class.isAssignableFrom(type)).as(type.getName()).isTrue();
            assertThat(type.getPackageName()).endsWith(".po");
            assertThat(type.getAnnotation(TableName.class)).isNotNull();
        });
        assertThat(typesNamed(classes, "DAO")).hasSize(1).allSatisfy(type -> {
            assertThat(EgonColaMapper.class.isAssignableFrom(type)).as(type.getName()).isTrue();
            assertThat(type.getPackageName()).endsWith(".dao");
        });
        assertThat(typesNamed(classes, "Repository")).hasSize(1).allSatisfy(type ->
                assertThat(EgonColaRepository.class.isAssignableFrom(type)).as(type.getName()).isTrue());
        assertThat(typesNamed(classes, "DomainServiceImpl")).hasSizeGreaterThanOrEqualTo(1).allSatisfy(type -> {
            assertThat(type.getSuperclass()).isEqualTo(Object.class);
            assertThat(type.getInterfaces()).anySatisfy(contract ->
                    assertThat(contract.getPackageName()).contains(".domain."));
            assertThat(type.getAnnotation(Transactional.class)).isNull();
            assertThat(type.getDeclaredMethods()).allSatisfy(method ->
                    assertThat(method.getAnnotation(Transactional.class)).as(method.getName()).isNull());
        });
    }

    private List<Class<?>> infrastructureClasses() throws Exception {
        String testPackage = getClass().getPackageName();
        String basePackage = testPackage.substring(0, testPackage.lastIndexOf('.')) + ".infrastructure";
        var resolver = new PathMatchingResourcePatternResolver(getClass().getClassLoader());
        var readers = new CachingMetadataReaderFactory(resolver);
        var classes = new ArrayList<Class<?>>();
        for (var resource : resolver.getResources("classpath*:"
                + ClassUtils.convertClassNameToResourcePath(basePackage) + "/**/*.class")) {
            var metadata = readers.getMetadataReader(resource).getClassMetadata();
            if (metadata.isIndependent()) {
                classes.add(Class.forName(metadata.getClassName(), false, resolver.getClassLoader()));
            }
        }
        return classes;
    }

    private static List<Class<?>> typesNamed(List<Class<?>> classes, String suffix) {
        return classes.stream().filter(type -> type.getSimpleName().endsWith(suffix)).toList();
    }
}
