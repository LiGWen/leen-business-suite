package com.leen.suite.manufacturing.repository;

import java.util.List;
import org.springframework.stereotype.Repository;

/** 物料清单、采购来源和工单配方的持久化边界。版本展开和预留决策在调用方完成。 */
@Repository
public class MaterialRepository {

    public record Part(long productId, String product, String code, int units, Long child) {}

    private final BomMapper bom;
    private final RecipeMapper recipes;
    private final MaterialPurchaseMapper purchases;

    MaterialRepository(BomMapper bom, RecipeMapper recipes, MaterialPurchaseMapper purchases) {
        this.bom = bom;
        this.recipes = recipes;
        this.purchases = purchases;
    }

    public int versionCount(String name) {
        return bom.versionCount(name);
    }

    public List<Part> parts() {
        return bom.parts();
    }

    public void attach(long assemblyId, long revisionId) {
        bom.insert(new BomMapper.Link(assemblyId, revisionId));
    }

    public void bindPurchase(long purchaseId, long componentId) {
        purchases.insert(new MaterialPurchaseMapper.Purchase(purchaseId, componentId));
    }

    public String materialCode(long purchaseId) {
        return purchases.materialCode(purchaseId);
    }

    public void bindRecipe(long workId, long productId, Long reject) {
        recipes.insert(new RecipeMapper.Recipe(workId, productId, reject));
    }

    public Long revision(long workId) {
        var recipe = recipes.selectById(workId);
        return recipe == null ? null : recipe.productId();
    }
}
