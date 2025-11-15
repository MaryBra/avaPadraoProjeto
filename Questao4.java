import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * PADRÕES: CHAIN OF RESPONSIBILITY + CIRCUIT BREAKER
 * Justificativa: Validações em cadeia com rollback, circuit breaker e timeouts individuais
 * Princípios SOLID: SRP, OCP, LSP, ISP, DIP
 */

// Documento fiscal com suporte a rollback
class DocumentoFiscal {
    private String xml;
    private boolean valido = true;
    private List<String> erros = new ArrayList<>();
    private boolean inseridoNoBanco = false;
    private boolean validadoSchema = false;
    private boolean calculosRealizados = false;
    private String numero;
    private Map<String, Object> metadados = new HashMap<>();
    
    public DocumentoFiscal(String xml, String numero) {
        this.xml = xml;
        this.numero = numero;
    }
    
    // Getters e Setters
    public String getXml() { return xml; }
    public boolean isValido() { return valido; }
    public void setValido(boolean valido) { this.valido = valido; }
    public List<String> getErros() { return erros; }
    public void adicionarErro(String erro) { erros.add(erro); }
    public boolean isInseridoNoBanco() { return inseridoNoBanco; }
    public void setInseridoNoBanco(boolean inserido) { this.inseridoNoBanco = inserido; }
    public boolean isValidadoSchema() { return validadoSchema; }
    public void setValidadoSchema(boolean validado) { this.validadoSchema = validado; }
    public boolean isCalculosRealizados() { return calculosRealizados; }
    public void setCalculosRealizados(boolean calculos) { this.calculosRealizados = calculos; }
    public String getNumero() { return numero; }
    public Map<String, Object> getMetadados() { return metadados; }
    
    public void adicionarMetadado(String chave, Object valor) {
        metadados.put(chave, valor);
    }
}

// Resultado da validação
class ResultadoValidacao {
    private boolean sucesso;
    private String mensagem;
    private boolean deveContinuar = true;
    private String validador;
    
    public ResultadoValidacao(boolean sucesso, String mensagem) {
        this.sucesso = sucesso;
        this.mensagem = mensagem;
    }
    
    public ResultadoValidacao(boolean sucesso, String mensagem, boolean deveContinuar) {
        this.sucesso = sucesso;
        this.mensagem = mensagem;
        this.deveContinuar = deveContinuar;
    }
    
    public ResultadoValidacao(boolean sucesso, String mensagem, boolean deveContinuar, String validador) {
        this.sucesso = sucesso;
        this.mensagem = mensagem;
        this.deveContinuar = deveContinuar;
        this.validador = validador;
    }
    
    // Getters
    public boolean isSucesso() { return sucesso; }
    public String getMensagem() { return mensagem; }
    public boolean isDeveContinuar() { return deveContinuar; }
    public String getValidador() { return validador; }
    
    public static ResultadoValidacao sucesso(String mensagem) {
        return new ResultadoValidacao(true, mensagem, true);
    }
    
    public static ResultadoValidacao falha(String mensagem) {
        return new ResultadoValidacao(false, mensagem, false);
    }
    
    public static ResultadoValidacao falhaContinuar(String mensagem) {
        return new ResultadoValidacao(false, mensagem, true);
    }
}

// Contexto para compartilhar estado entre validadores
class ContextoValidacao {
    private final AtomicInteger validacoesFalhas = new AtomicInteger(0);
    private boolean circuitBreakerAtivado = false;
    private final List<String> validadoresExecutados = new ArrayList<>();
    private final List<String> validadoresComRollback = new ArrayList<>();
    
    public void incrementarFalhas() {
        int falhas = validacoesFalhas.incrementAndGet();
        if (falhas >= 3) {
            circuitBreakerAtivado = true;
            System.out.println("🔴 CIRCUIT BREAKER ATIVADO - 3 falhas consecutivas");
        }
    }
    
    public void resetarFalhas() {
        validacoesFalhas.set(0);
        circuitBreakerAtivado = false;
    }
    
    public boolean isCircuitBreakerAtivado() {
        return circuitBreakerAtivado;
    }
    
    public int getValidacoesFalhas() {
        return validacoesFalhas.get();
    }
    
    public void registrarValidadorExecutado(String validador) {
        validadoresExecutados.add(validador);
    }
    
    public void registrarValidadorComRollback(String validador) {
        validadoresComRollback.add(validador);
    }
    
    public List<String> getValidadoresExecutados() {
        return new ArrayList<>(validadoresExecutados);
    }
    
    public List<String> getValidadoresComRollback() {
        return new ArrayList<>(validadoresComRollback);
    }
}

// Interface do validador - ISP: Interface específica para validação
interface Validador {
    ResultadoValidacao validar(DocumentoFiscal documento, ContextoValidacao contexto);
    void rollback(DocumentoFiscal documento);
    String getNome();
    long getTimeoutMillis();
    boolean deveExecutar(ContextoValidacao contexto);
}

// Chain of Responsibility com Circuit Breaker
class CadeiaValidacao {
    private final List<Validador> validadores = new ArrayList<>();
    private final ExecutorService executor;
    private final boolean paralelizar;
    
    public CadeiaValidacao() {
        this(false);
    }
    
    public CadeiaValidacao(boolean paralelizar) {
        this.paralelizar = paralelizar;
        this.executor = Executors.newCachedThreadPool();
    }
    
    // OCP: Novos validadores podem ser adicionados sem modificar a cadeia
    public void adicionarValidador(Validador validador) {
        validadores.add(validador);
    }
    
    public void adicionarValidadores(List<Validador> validadores) {
        this.validadores.addAll(validadores);
    }
    
    public ResultadoValidacao executarValidacao(DocumentoFiscal documento) {
        ContextoValidacao contexto = new ContextoValidacao();
        List<Validador> validadoresExecutados = new ArrayList<>();
        
        System.out.println("🔍 INICIANDO VALIDAÇÃO EM CADEIA");
        
        try {
            for (Validador validador : validadores) {
                // Circuit Breaker
                if (contexto.isCircuitBreakerAtivado()) {
                    System.out.println("🔴 Validação interrompida pelo Circuit Breaker");
                    executarRollbacks(validadoresExecutados, documento);
                    return ResultadoValidacao.falha("Circuit breaker ativado - validação interrompida");
                }
                
                // Validações condicionais
                if (!validador.deveExecutar(contexto)) {
                    System.out.printf("⏭️  Validador %s pulado (condicional)%n", validador.getNome());
                    continue;
                }
                
                // Execução com timeout
                ResultadoValidacao resultado = executarComTimeout(validador, documento, contexto);
                contexto.registrarValidadorExecutado(validador.getNome());
                validadoresExecutados.add(validador);
                
                System.out.printf("%s %s: %s%n", 
                    resultado.isSucesso() ? "✅" : "❌",
                    validador.getNome(), 
                    resultado.getMensagem());
                
                if (!resultado.isSucesso()) {
                    contexto.incrementarFalhas();
                }
                
                if (!resultado.isDeveContinuar()) {
                    System.out.println("🛑 Cadeia interrompida por validador");
                    executarRollbacks(validadoresExecutados, documento);
                    return resultado;
                }
            }
            
            System.out.println("🎉 TODAS AS VALIDAÇÕES FORAM BEM-SUCEDIDAS");
            return ResultadoValidacao.sucesso("Documento válido e processado com sucesso");
            
        } catch (Exception e) {
            System.out.println("💥 Erro durante validação: " + e.getMessage());
            executarRollbacks(validadoresExecutados, documento);
            return ResultadoValidacao.falha("Erro durante validação: " + e.getMessage());
        }
    }
    
    private ResultadoValidacao executarComTimeout(Validador validador, DocumentoFiscal documento, ContextoValidacao contexto) {
        if (paralelizar) {
            return executarParalelo(validador, documento, contexto);
        } else {
            return executarSequencial(validador, documento, contexto);
        }
    }
    
    private ResultadoValidacao executarSequencial(Validador validador, DocumentoFiscal documento, ContextoValidacao contexto) {
        try {
            long inicio = System.currentTimeMillis();
            ResultadoValidacao resultado = validador.validar(documento, contexto);
            long duracao = System.currentTimeMillis() - inicio;
            
            if (duracao > validador.getTimeoutMillis()) {
                System.out.printf("⚠️  Validador %s executou em %dms (próximo do timeout)%n", 
                                validador.getNome(), duracao);
            }
            
            return resultado;
        } catch (Exception e) {
            return ResultadoValidacao.falha("Erro no validador " + validador.getNome() + ": " + e.getMessage());
        }
    }
    
    private ResultadoValidacao executarParalelo(Validador validador, DocumentoFiscal documento, ContextoValidacao contexto) {
        Future<ResultadoValidacao> future = executor.submit(() -> validador.validar(documento, contexto));
        
        try {
            return future.get(validador.getTimeoutMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            return ResultadoValidacao.falha("Timeout no validador " + validador.getNome());
        } catch (Exception e) {
            return ResultadoValidacao.falha("Erro no validador " + validador.getNome() + ": " + e.getMessage());
        }
    }
    
    private void executarRollbacks(List<Validador> validadores, DocumentoFiscal documento) {
        System.out.println("↩️  Executando rollbacks...");
        // Rollback na ordem inversa da execução
        for (int i = validadores.size() - 1; i >= 0; i--) {
            try {
                validadores.get(i).rollback(documento);
            } catch (Exception e) {
                System.out.printf("⚠️  Erro no rollback do validador %s: %s%n", 
                                validadores.get(i).getNome(), e.getMessage());
            }
        }
    }
    
    public void shutdown() {
        executor.shutdown();
    }
}

// Implementações dos validadores - SRP: Cada validador tem responsabilidade única
class ValidadorSchemaXML implements Validador {
    @Override
    public ResultadoValidacao validar(DocumentoFiscal documento, ContextoValidacao contexto) {
        try {
            Thread.sleep(800); // Simula processamento
            documento.setValidadoSchema(true);
            
            // Simulação de validação XSD
            boolean sucesso = documento.getXml() != null && 
                             documento.getXml().contains("<nfe>") &&
                             documento.getXml().length() > 100;
            
            if (sucesso) {
                documento.adicionarMetadado("schemaValidado", true);
                documento.adicionarMetadado("versaoSchema", "4.0");
                return ResultadoValidacao.sucesso("Schema XML válido");
            } else {
                return ResultadoValidacao.falha("Schema XML inválido");
            }
        } catch (InterruptedException e) {
            return ResultadoValidacao.falha("Validação de schema interrompida");
        }
    }
    
    @Override
    public void rollback(DocumentoFiscal documento) {
        documento.setValidadoSchema(false);
        documento.getMetadados().remove("schemaValidado");
        documento.getMetadados().remove("versaoSchema");
    }
    
    @Override
    public String getNome() { return "ValidadorSchemaXML"; }
    
    @Override
    public long getTimeoutMillis() { return 5000; }
    
    @Override
    public boolean deveExecutar(ContextoValidacao contexto) {
        return true; // Sempre executa
    }
}

class ValidadorCertificadoDigital implements Validador {
    @Override
    public ResultadoValidacao validar(DocumentoFiscal documento, ContextoValidacao contexto) {
        try {
            Thread.sleep(600);
            
            // Simulação de validação de certificado
            boolean certificadoValido = Math.random() > 0.2; // 80% de sucesso
            boolean naoRevogado = Math.random() > 0.1; // 90% de sucesso
            
            if (certificadoValido && naoRevogado) {
                documento.adicionarMetadado("certificadoValido", true);
                documento.adicionarMetadado("dataValidade", new Date());
                return ResultadoValidacao.sucesso("Certificado digital válido e não revogado");
            } else if (!certificadoValido) {
                return ResultadoValidacao.falha("Certificado digital expirado");
            } else {
                return ResultadoValidacao.falha("Certificado digital revogado");
            }
        } catch (InterruptedException e) {
            return ResultadoValidacao.falha("Validação de certificado interrompida");
        }
    }
    
    @Override
    public void rollback(DocumentoFiscal documento) {
        documento.getMetadados().remove("certificadoValido");
        documento.getMetadados().remove("dataValidade");
    }
    
    @Override
    public String getNome() { return "ValidadorCertificadoDigital"; }
    
    @Override
    public long getTimeoutMillis() { return 3000; }
    
    @Override
    public boolean deveExecutar(ContextoValidacao contexto) {
        return true; // Sempre executa
    }
}

class ValidadorRegrasFiscais implements Validador {
    @Override
    public ResultadoValidacao validar(DocumentoFiscal documento, ContextoValidacao contexto) {
        try {
            Thread.sleep(1200);
            
            // Só executa se os validadores anteriores passaram
            if (!contexto.getValidadoresExecutados().contains("ValidadorSchemaXML") ||
                !contexto.getValidadoresExecutados().contains("ValidadorCertificadoDigital")) {
                return ResultadoValidacao.falhaContinuar("Validações anteriores necessárias");
            }
            
            documento.setCalculosRealizados(true);
            
            // Simulação de cálculo de impostos
            boolean calculoCorreto = Math.random() > 0.15; // 85% de sucesso
            boolean tributosConsistentes = Math.random() > 0.1; // 90% de sucesso
            
            if (calculoCorreto && tributosConsistentes) {
                documento.adicionarMetadado("impostosCalculados", true);
                documento.adicionarMetadado("valorICMS", 150.75);
                documento.adicionarMetadado("valorIPI", 45.20);
                return ResultadoValidacao.sucesso("Regras fiscais validadas - impostos calculados corretamente");
            } else {
                return ResultadoValidacao.falha("Erro no cálculo de impostos");
            }
        } catch (InterruptedException e) {
            return ResultadoValidacao.falha("Validação fiscal interrompida");
        }
    }
    
    @Override
    public void rollback(DocumentoFiscal documento) {
        documento.setCalculosRealizados(false);
        documento.getMetadados().remove("impostosCalculados");
        documento.getMetadados().remove("valorICMS");
        documento.getMetadados().remove("valorIPI");
    }
    
    @Override
    public String getNome() { return "ValidadorRegrasFiscais"; }
    
    @Override
    public long getTimeoutMillis() { return 7000; }
    
    @Override
    public boolean deveExecutar(ContextoValidacao contexto) {
        // Só executa se schema e certificado foram validados
        return contexto.getValidadoresExecutados().contains("ValidadorSchemaXML") &&
               contexto.getValidadoresExecutados().contains("ValidadorCertificadoDigital");
    }
}

class ValidadorBancoDados implements Validador {
    @Override
    public ResultadoValidacao validar(DocumentoFiscal documento, ContextoValidacao contexto) {
        try {
            Thread.sleep(500);
            
            documento.setInseridoNoBanco(true);
            contexto.registrarValidadorComRollback(getNome());
            
            // Simulação de verificação de duplicidade
            boolean duplicado = Math.random() > 0.9; // 10% de chance de duplicado
            
            if (!duplicado) {
                documento.adicionarMetadado("idRegistro", "DB_" + documento.getNumero());
                return ResultadoValidacao.sucesso("Documento único - inserido no banco");
            } else {
                return ResultadoValidacao.falha("Documento duplicado no banco de dados");
            }
        } catch (InterruptedException e) {
            return ResultadoValidacao.falha("Validação de banco interrompida");
        }
    }
    
    @Override
    public void rollback(DocumentoFiscal documento) {
        if (documento.isInseridoNoBanco()) {
            System.out.println("   ↪️  Rollback: Removendo documento " + documento.getNumero() + " do banco");
            documento.setInseridoNoBanco(false);
            documento.getMetadados().remove("idRegistro");
        }
    }
    
    @Override
    public String getNome() { return "ValidadorBancoDados"; }
    
    @Override
    public long getTimeoutMillis() { return 4000; }
    
    @Override
    public boolean deveExecutar(ContextoValidacao contexto) {
        return true; // Sempre tenta inserir no banco
    }
}

class ValidadorServicoSEFAZ implements Validador {
    @Override
    public ResultadoValidacao validar(DocumentoFiscal documento, ContextoValidacao contexto) {
        try {
            Thread.sleep(2000);
            
            // Só executa se os validadores fiscais passaram
            if (!contexto.getValidadoresExecutados().contains("ValidadorRegrasFiscais")) {
                return ResultadoValidacao.falhaContinuar("Validação fiscal necessária");
            }
            
            // Simulação de consulta SEFAZ
            boolean sefazDisponivel = Math.random() > 0.3; // 70% de disponibilidade
            boolean autorizado = Math.random() > 0.2; // 80% de autorização
            
            if (sefazDisponivel && autorizado) {
                documento.adicionarMetadado("sefazAutorizado", true);
                documento.adicionarMetadado("protocolo", "SEFAZ_" + System.currentTimeMillis());
                return ResultadoValidacao.sucesso("SEFAZ - Autorização concedida");
            } else if (!sefazDisponivel) {
                return ResultadoValidacao.falha("SEFAZ indisponível no momento");
            } else {
                return ResultadoValidacao.falha("SEFAZ - Autorização negada");
            }
        } catch (InterruptedException e) {
            return ResultadoValidacao.falha("Consulta SEFAZ interrompida");
        }
    }
    
    @Override
    public void rollback(DocumentoFiscal documento) {
        documento.getMetadados().remove("sefazAutorizado");
        documento.getMetadados().remove("protocolo");
        System.out.println("   ↪️  Rollback: Cancelando autorização SEFAZ");
    }
    
    @Override
    public String getNome() { return "ValidadorServicoSEFAZ"; }
    
    @Override
    public long getTimeoutMillis() { return 10000; }
    
    @Override
    public boolean deveExecutar(ContextoValidacao contexto) {
        // Só executa se as regras fiscais foram validadas
        return contexto.getValidadoresExecutados().contains("ValidadorRegrasFiscais");
    }
}

// Demonstração do uso
public class Questao4 {
    public static void main(String[] args) {
        System.out.println("=== DEMONSTRAÇÃO CHAIN OF RESPONSIBILITY + CIRCUIT BREAKER ===\n");
        
        CadeiaValidacao cadeia = new CadeiaValidacao();
        
        // Adicionar validadores na ordem especificada - OCP
        cadeia.adicionarValidador(new ValidadorSchemaXML());
        cadeia.adicionarValidador(new ValidadorCertificadoDigital());
        cadeia.adicionarValidador(new ValidadorRegrasFiscais());
        cadeia.adicionarValidador(new ValidadorBancoDados());
        cadeia.adicionarValidador(new ValidadorServicoSEFAZ());
        
        // Teste com documento válido
        System.out.println("📄 TESTE 1 - Documento válido:");
        DocumentoFiscal doc1 = new DocumentoFiscal("<nfe>...</nfe>", "NF001");
        ResultadoValidacao resultado1 = cadeia.executarValidacao(doc1);
        System.out.println("📋 Resultado final: " + resultado1.getMensagem() + "\n");
        
        // Teste com documento inválido (para demonstrar circuit breaker)
        System.out.println("📄 TESTE 2 - Documento inválido (demonstra Circuit Breaker):");
        DocumentoFiscal doc2 = new DocumentoFiscal("", "NF002"); // XML vazio
        ResultadoValidacao resultado2 = cadeia.executarValidacao(doc2);
        System.out.println("📋 Resultado final: " + resultado2.getMensagem() + "\n");
        
        // Teste com falha condicional
        System.out.println("📄 TESTE 3 - Falha condicional (certificado inválido):");
        DocumentoFiscal doc3 = new DocumentoFiscal("<nfe>...</nfe>", "NF003");
        // Simulando múltiplas falhas para ativar circuit breaker
        for (int i = 0; i < 4; i++) {
            cadeia.executarValidacao(new DocumentoFiscal("", "NF00" + (4 + i)));
        }
        
        cadeia.shutdown();
    }
}