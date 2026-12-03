# Resenha Craft 6.0.0 — porte para NeoForge 1.21.1

Projeto: ModDevGradle 2.0.149, NeoForge 21.1.268, Java 21 (toolchain), mod id `resenhacraft`.

## Como rodar
- `gradlew build` → `build/libs/resenhacraft-6.0.0+neoforge-1.21.1.jar`
- `gradlew runClient` → jogo normal
- `gradlew runAutotest` → teste automático (pasta `run-autotest`): cria um mundo, vai até uma vila, confere o estádio,
  coloca e toca uma caixa de festa e uma TV, abre o catálogo do pedreiro e faz uma obra. Prints em `run-autotest/screenshots`,
  linhas "AUTOTEST" no log. Só liga com `-Dresenhacraft.autotest=true` (no jar normal não faz nada).

## Como foi portado
A lógica ficou quase igual à versão Fabric 26.3. O pacote `com.boombox.compat` imita as APIs do 26.3 que o mod usa,
por cima do 1.21.1:
- `compat.fabric`: rede (payloads), ticks, ciclo de vida, teclas, HUD, atributos, renderizadores — ligados aos eventos do NeoForge.
- `compat.render`: SubmitNodeCollector, render states de bloco/entidade, ItemStackRenderState, RenderTypes (desenha na hora).
- `compat.gui.GuiGraphicsExtractor` (sobre GuiGraphics), `compat.ValueInput/ValueOutput` (sobre NBT), `Nbt`, `Colors`, `Food`, `Results`, `Reg`, `Codecs`.
- Renderizadores de personagens (Seu Zé, DJ Leo, ravers, segurança), a boombox na mão e a pulseira foram reescritos no estilo 1.21.1.
- Mixins refeitos para 1.21.1 (câmera da sinuca, entrada, cliques, papagaio, tremor do grave, braços segurando a caixa,
  esconder item na mão, bebidas, remoção de bloco-entidade).
- Recursos: `items/` virou `models/item/` (caixas e TVs com `builtin/entity` + renderizador próprio); `equipment/` virou
  textura de armadura; receitas com ingredientes no formato 1.21.1; as 40 estruturas `.nbt` com DataVersion 3955,
  paleta `Name/Properties` e texto de placa em JSON (nenhum bloco precisou ser trocado). Casas `.nbt` salvas no 26.3
  na pasta local também são convertidas ao carregar.

## O que ficou diferente / não portado
- Fone de ouvido: virou capacete sem proteção (textura em `textures/models/armor/headphones_layer_1.png`).
- Bebidas: animação de beber mantida (mixin); som/partículas de consumo seguem o padrão do 1.21.1.
- Ovos de spawn: `SpawnEggItem` com tinta branca (as texturas próprias continuam).
- Ordem de desenho (`order()`) do 26.3 é ignorada; feixes usam um tipo de render próprio (shader do raio, sem gravar profundidade).
- Títulos de quadros perdem a cor (o 1.21.1 não tem título/autor no JSON; usa a tradução padrão).
- Teste visual de cliente da Fabric (`BoomboxVisualTest`, 3,4 mil linhas) não foi portado; no lugar há o `runAutotest`, mais curto.
- `runServer` não foi testado (precisa aceitar o EULA em `run/eula.txt`, decisão sua).
- Aviso no log: blocos da mesa de sinuca nas estruturas trazem dados de bloco-entidade em partes que não têm (inofensivo).
- Não testado em jogo: Simple Voice Chat (microfone), sinuca, futebol/vôlei jogados, truco, trio elétrico, réveillon, telas além do catálogo.

## Atualização (03/12/2026)
Trazidas da fonte Fabric as correções de `CasasScreen`, `Casas` (4.1: terreno do tamanho exato da casa, chão na altura
do bloco clicado ou na superfície da água, morro com `Math.abs(top - chão) > 2`), `Furnisher` e `Plantas` (os 4
arquivos foram portados de novo a partir da fonte atual). O `hasVideo` da TV já estava no porte. O `runAutotest` passou de novo.
O `BoomboxVisualTest` não existe no porte, então a troca `boombox:` → `resenhacraft:` dos comandos dele não se aplica.

## Atualização para 6.0.0 (03/12/2026)
- As mudanças da 5.1.0 e da 6.0.0 foram trazidas com um merge de 3 vias (fonte v5.0.0 → v6.0.0 aplicada sobre o porte): `Terrain`, `CasaItems` (ovo do pedreiro e Livro de Casas), taxa do pedreiro, `Furnisher` com estilos, `decorate()` e `bathroom()`, `Plantas.fromSchem()` (.schem).
- As 10 casas "Boombox" saíram; ficam as 14 kogtyv. O autoteste agora compra `kogtyv_persa_pequena_1`.
- Ajustes de API para 1.21.1: `ChiseledBookShelfBlock.FACING` vira `HorizontalDirectionalBlock.FACING`, o NBT do `.schem` é lido pelos helpers `compat.Nbt` (que ganhou `getShortOr`), e `Item.use` devolve `InteractionResultHolder`.
