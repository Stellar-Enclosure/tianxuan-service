package top.egon.cola.platform.tianxuan.starter;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import top.egon.cola.component.common.mybatis.autoconfigure.EgonColaMybatisPlusProperties;
import top.egon.cola.component.dtp.config.DtpTaskContextAutoConfiguration;
import top.egon.cola.component.dtp.config.DynamicThreadPoolAutoConfig;

@SpringBootApplication(
        scanBasePackages = "top.egon.cola.platform.tianxuan",
        exclude = {
                DynamicThreadPoolAutoConfig.class,
                DtpTaskContextAutoConfiguration.class
        }
)
@EnableConfigurationProperties(EgonColaMybatisPlusProperties.class)
@MapperScan(basePackages = "top.egon.cola.platform.tianxuan.infrastructure", annotationClass = Mapper.class)
public class OrganizationApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrganizationApplication.class, args);
    }
}
