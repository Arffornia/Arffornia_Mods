package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Either;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads {@code data/<namespace>/arffornia_tutorial/<id>.json} on start and {@code /reload}. Unlike a plain JSON
 * listener, a file with broken JSON still reaches the registry, so the previous version of that tutorial stays.
 */
public final class TutorialLoader extends SimplePreparableReloadListener<Map<ResourceLocation, Either<JsonElement, String>>> {
    private static final FileToIdConverter FILES = FileToIdConverter.json(TutorialRegistry.DIRECTORY);

    @Override
    protected Map<ResourceLocation, Either<JsonElement, String>> prepare(ResourceManager resources, ProfilerFiller profiler) {
        Map<ResourceLocation, Either<JsonElement, String>> files = new HashMap<>();
        for (Map.Entry<ResourceLocation, Resource> entry : FILES.listMatchingResources(resources).entrySet()) {
            ResourceLocation id = FILES.fileToId(entry.getKey());
            try (Reader reader = entry.getValue().openAsReader()) {
                files.put(id, Either.left(JsonParser.parseReader(reader)));
            } catch (Exception e) {
                files.put(id, Either.right("not valid JSON: " + e.getMessage()));
            }
        }
        return files;
    }

    @Override
    protected void apply(Map<ResourceLocation, Either<JsonElement, String>> files, ResourceManager resources, ProfilerFiller profiler) {
        List<TutorialRegistry.LoadError> errors = TutorialRegistry.apply(files);
        errors.forEach(error -> Arffornia.LOGGER.error("Tutorial refused, previous version kept: {}", error));
        Arffornia.LOGGER.info("Loaded {} tutorials ({} refused)", TutorialRegistry.all().size(), errors.size());
        Tutorials.onReload();
    }
}
