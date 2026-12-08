package br.com.fiap.fiapx.bdd;

import br.com.fiap.fiapx.shared.infrastructure.wiring.PlatformResource;
import io.quarkiverse.cucumber.CucumberOptions;
import io.quarkiverse.cucumber.CucumberQuarkusTest;
import io.quarkus.test.common.QuarkusTestResource;

// O nome TEM de terminar em Test. Na Fase 4 a suite se chamava SagaBddSuite e so rodava num
// profile com <includes> explicito; nos includes padrao do surefire ela seria ignorada em
// silencio, com build verde e BDD nunca executado.
@CucumberOptions(features = "classpath:features", glue = "br.com.fiap.fiapx.bdd")
@QuarkusTestResource(PlatformResource.class)
class AcessoNegadoBddTest extends CucumberQuarkusTest {
}
