package com.example.nutritracker.feature.meal

import com.example.nutritracker.data.entity.*
import com.example.nutritracker.feature.camera.NutritionResult.FoodItem
import com.google.gson.Gson

fun Meal.parts():List<FoodItem> = foodItemsJson?.let {
    runCatching { Gson().fromJson(it, Array<FoodItem>::class.java).toList() }.getOrNull()
}.orEmpty()

fun dishSnapshot(title:String, rows:List<IngredientDraft>, cooked:Double?):Meal {
    val items=rows.map { r ->
        val f=r.food
        val a=if(r.total==null) 0.0 else requireNotNull(r.amount)/100
        FoodItem(if(r.total==null) r.name+"（未计 · "+r.note+"）" else r.name,
            a*100,r.total ?: 0.0,(f?.proteins100 ?: 0.0)*a,(f?.fat100 ?: 0.0)*a,
            (f?.carbohydrates100 ?: 0.0)*a,f?.fiber100?.times(a),f?.sugars100?.times(a),
            f?.saturatedFat100?.times(a),f?.sodium100?.times(a),f?.cholesterol100?.times(a))
    }
    val weight=cooked ?: 100.0
    require(weight.isFinite() && weight>0)
    val scale=100/weight
    fun sum(get:(FoodItem)->Double?)=items.mapNotNull(get).takeIf { it.isNotEmpty() }?.sum()?.times(scale)
    return Meal(name=title,source=MealSource.RECIPE,portionLabel=if(cooked==null) "整份" else "成品",
        portionGrams=weight,energyKcal100=items.sumOf { it.calories }*scale,
        carbohydrates100=items.sumOf { it.carbs }*scale,proteins100=items.sumOf { it.protein }*scale,
        fat100=items.sumOf { it.fat }*scale,fiber100=sum { it.fiberG },sugars100=sum { it.sugarsG },
        saturatedFat100=sum { it.saturatedFatG },sodium100=sum { it.sodiumMg },
        cholesterol100=sum { it.cholesterolMg },foodItemsJson=Gson().toJson(items))
}
