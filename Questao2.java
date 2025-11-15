import java.util.HashMap;
import java.util.Map;

/**
 * PADRÃO ADAPTER APLICADO
 * Justificativa: Conversão bidirecional entre interface moderna e sistema legado
 * Princípios SOLID: SRP, OCP, LSP, ISP, DIP
 */

// Sistema legado com interface complexa
class SistemaBancarioLegado {
    public Map<String, Object> processarTransacao(Map<String, Object> parametros) {
        // Simulação do processamento legado complexo
        String numeroCartao = (String) parametros.get("numeroCartao");
        double valor = (Double) parametros.get("valor");
        int codigoMoeda = (Integer) parametros.get("codigoMoeda");
        String codigoSeguranca = (String) parametros.get("codigoSeguranca");
        
        // Valida campos obrigatórios do legado
        if (codigoSeguranca == null || codigoSeguranca.length() != 3) {
            throw new IllegalArgumentException("Código de segurança inválido no sistema legado");
        }
        
        Map<String, Object> resposta = new HashMap<>();
        resposta.put("status", valor < 10000 ? "APROVADA" : "ANALISE");
        resposta.put("codigoAutorizacao", "LEG" + System.currentTimeMillis());
        resposta.put("codigoMoeda", codigoMoeda);
        resposta.put("mensagemLegado", "Processado pelo sistema legado");
        
        return resposta;
    }
    
    // Método legado adicional para demonstração
    public Map<String, Object> consultarTransacao(String codigoLegado) {
        Map<String, Object> resposta = new HashMap<>();
        resposta.put("status", "CONCLUIDA");
        resposta.put("codigoLegado", codigoLegado);
        return resposta;
    }
}

// Interface moderna atualizada
interface ProcessadorTransacoes {
    RespostaTransacao autorizar(String cartao, double valor, String moeda);
    RespostaTransacao consultar(String codigoAutorizacao);
}

class RespostaTransacao {
    private String status;
    private String codigoAutorizacao;
    private String moeda;
    private String mensagem;
    
    public RespostaTransacao(String status, String codigoAutorizacao, String moeda, String mensagem) {
        this.status = status;
        this.codigoAutorizacao = codigoAutorizacao;
        this.moeda = moeda;
        this.mensagem = mensagem;
    }
    
    // Getters
    public String getStatus() { return status; }
    public String getCodigoAutorizacao() { return codigoAutorizacao; }
    public String getMoeda() { return moeda; }
    public String getMensagem() { return mensagem; }
    
    @Override
    public String toString() {
        return String.format("Status: %s, Auth: %s, Moeda: %s, Mensagem: %s", 
                           status, codigoAutorizacao, moeda, mensagem);
    }
}

// Mapeador para conversão de moedas - SRP
class MapeadorMoedas {
    private static final Map<String, Integer> MOEDA_PARA_CODIGO = Map.of(
        "USD", 1,
        "EUR", 2,
        "BRL", 3,
        "GBP", 4,
        "JPY", 5
    );
    
    private static final Map<Integer, String> CODIGO_PARA_MOEDA = Map.of(
        1, "USD",
        2, "EUR", 
        3, "BRL",
        4, "GBP",
        5, "JPY"
    );
    
    public int paraCodigoLegado(String moeda) {
        Integer codigo = MOEDA_PARA_CODIGO.get(moeda.toUpperCase());
        if (codigo == null) {
            throw new IllegalArgumentException("Moeda não suportada: " + moeda);
        }
        return codigo;
    }
    
    public String paraMoedaModerno(int codigo) {
        String moeda = CODIGO_PARA_MOEDA.get(codigo);
        if (moeda == null) {
            throw new IllegalArgumentException("Código de moeda inválido: " + codigo);
        }
        return moeda;
    }
    
    // OCP: Novas moedas podem ser adicionadas sem modificar o adapter
    public void adicionarMoeda(String moeda, int codigo) {
        // Implementação para extensão futura
    }
}

// Adapter bidirecional
class AdaptadorProcessadorTransacoes implements ProcessadorTransacoes {
    private final SistemaBancarioLegado legado;
    private final MapeadorMoedas mapeadorMoedas;
    
    public AdaptadorProcessadorTransacoes(SistemaBancarioLegado legado) {
        this.legado = legado;
        this.mapeadorMoedas = new MapeadorMoedas();
    }
    
    @Override
    public RespostaTransacao autorizar(String cartao, double valor, String moeda) {
        // Converter da interface moderna para a legada
        Map<String, Object> parametrosLegado = converterRequisicaoParaLegado(cartao, valor, moeda);
        
        // Processar no legado
        Map<String, Object> respostaLegado = legado.processarTransacao(parametrosLegado);
        
        // Converter resposta do legado para formato moderno
        return converterRespostaLegadoParaModerno(respostaLegado);
    }
    
    @Override
    public RespostaTransacao consultar(String codigoAutorizacao) {
        // Converter código moderno para formato legado se necessário
        String codigoLegado = converterCodigoAutorizacao(codigoAutorizacao);
        
        Map<String, Object> respostaLegado = legado.consultarTransacao(codigoLegado);
        
        return converterRespostaLegadoParaModerno(respostaLegado);
    }
    
    private Map<String, Object> converterRequisicaoParaLegado(String cartao, double valor, String moeda) {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("numeroCartao", cartao);
        parametros.put("valor", valor);
        parametros.put("codigoMoeda", mapeadorMoedas.paraCodigoLegado(moeda));
        
        // Campo obrigatório do legado que não existe na interface moderna
        parametros.put("codigoSeguranca", "001"); // Valor default
        
        // Outros campos obrigatórios do legado
        parametros.put("tipoTransacao", 1);
        parametros.put("canal", "API_ADAPTER");
        
        return parametros;
    }
    
    private RespostaTransacao converterRespostaLegadoParaModerno(Map<String, Object> respostaLegado) {
        String status = (String) respostaLegado.get("status");
        String codigoAutorizacao = (String) respostaLegado.get("codigoAutorizacao");
        Integer codigoMoeda = (Integer) respostaLegado.get("codigoMoeda");
        String mensagem = (String) respostaLegado.get("mensagemLegado");
        
        String moeda = codigoMoeda != null ? mapeadorMoedas.paraMoedaModerno(codigoMoeda) : "USD";
        
        return new RespostaTransacao(status, codigoAutorizacao, moeda, 
                                   mensagem != null ? mensagem : "Processado via Adapter");
    }
    
    private String converterCodigoAutorizacao(String codigoModerno) {
        // Simples conversão - em caso real poderia ser mais complexa
        return codigoModerno.replace("MOD", "LEG");
    }
}

// Demonstração do uso
public class Questao2 {
    public static void main(String[] args) {
        System.out.println("=== DEMONSTRAÇÃO ADAPTER PATTERN ===");
        
        SistemaBancarioLegado legado = new SistemaBancarioLegado();
        ProcessadorTransacoes processador = new AdaptadorProcessadorTransacoes(legado);
        
        // Teste de autorização
        System.out.println("1. Autorizando transação:");
        RespostaTransacao resposta1 = processador.autorizar("1234-5678-9012-3456", 150.50, "BRL");
        System.out.println("   " + resposta1);
        
        System.out.println("2. Autorizando transação em USD:");
        RespostaTransacao resposta2 = processador.autorizar("9876-5432-1098-7654", 500.00, "USD");
        System.out.println("   " + resposta2);
        
        System.out.println("3. Consultando transação:");
        RespostaTransacao resposta3 = processador.consultar("MOD123456");
        System.out.println("   " + resposta3);
        
        // Demonstra tratamento de erro
        try {
            System.out.println("4. Tentando moeda não suportada:");
            processador.autorizar("1111-2222-3333-4444", 100.00, "XYZ");
        } catch (IllegalArgumentException e) {
            System.out.println("   ERRO: " + e.getMessage());
        }
    }
}