package app.orcinus.shadow.slicing.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import app.orcinus.shadow.core.model.AssemblyAction
import app.orcinus.shadow.core.model.Axis
import app.orcinus.shadow.core.model.BedShape
import app.orcinus.shadow.core.model.BedShapeKind
import app.orcinus.shadow.core.model.BrimPoint
import app.orcinus.shadow.core.model.ColorDecomposeMode
import app.orcinus.shadow.core.model.ComparedPresets
import app.orcinus.shadow.core.model.ConfigExportKind
import app.orcinus.shadow.core.model.ConfigOverwriteAnswer
import app.orcinus.shadow.core.model.CopyPlacement
import app.orcinus.shadow.core.model.CreateFilamentRequest
import app.orcinus.shadow.core.model.CutGroove
import app.orcinus.shadow.core.model.CutPartSelection
import app.orcinus.shadow.core.model.EmbossTransform
import app.orcinus.shadow.core.model.ExportedMesh
import app.orcinus.shadow.core.model.ExtruderCopy
import app.orcinus.shadow.core.model.FilamentPresetChoice
import app.orcinus.shadow.core.model.FlowRateCalibration
import app.orcinus.shadow.core.model.FlushVolumesChange
import app.orcinus.shadow.core.model.LayerHeightEdit
import app.orcinus.shadow.core.model.MeasureReset
import app.orcinus.shadow.core.model.MeshBooleanOperation
import app.orcinus.shadow.core.model.MeshExportOutcome
import app.orcinus.shadow.core.model.MeshFormat
import app.orcinus.shadow.core.model.ModelLoad
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.core.model.ModelSettings
import app.orcinus.shadow.core.model.ModelSettingsOutcome
import app.orcinus.shadow.core.model.ObjectEdit
import app.orcinus.shadow.core.model.OutputPath
import app.orcinus.shadow.core.model.PaintKind
import app.orcinus.shadow.core.model.PaintPlacement
import app.orcinus.shadow.core.model.PaintStroke
import app.orcinus.shadow.core.model.PaintTool
import app.orcinus.shadow.core.model.PaintedFacets
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.PresetChangeAction
import app.orcinus.shadow.core.model.PresetKind
import app.orcinus.shadow.core.model.ProfileCheckAnswer
import app.orcinus.shadow.core.model.ProfileId
import app.orcinus.shadow.core.model.ProjectSaveOutcome
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.SelectedCopy
import app.orcinus.shadow.core.model.SettingsMode
import app.orcinus.shadow.core.model.SimplifyConfig
import app.orcinus.shadow.core.model.SimplifyOutcome
import app.orcinus.shadow.core.model.SliceFailureCode
import app.orcinus.shadow.core.model.SliceJobId
import app.orcinus.shadow.core.model.SliceOutcome
import app.orcinus.shadow.core.model.SliceRequest
import app.orcinus.shadow.core.model.SlicedPlates
import app.orcinus.shadow.core.model.SvgFileEdit
import app.orcinus.shadow.core.model.TextureMeshRepair
import app.orcinus.shadow.core.model.TexturePaintingRequest
import app.orcinus.shadow.core.model.ThumbnailImage
import app.orcinus.shadow.core.model.ThumbnailSize
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.core.model.VolumeManipulation
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.clippingPlaneOf
import app.orcinus.shadow.core.model.cutConnectors
import app.orcinus.shadow.core.model.numbers
import app.orcinus.shadow.core.model.paintRaysOf
import app.orcinus.shadow.slicing.api.AppConfigStore
import app.orcinus.shadow.slicing.api.BrimEarsEditor
import app.orcinus.shadow.slicing.api.EmbossEditor
import app.orcinus.shadow.slicing.api.LayerHeightEditor
import app.orcinus.shadow.slicing.api.PlateInspector
import app.orcinus.shadow.slicing.api.PlateMeasurer
import app.orcinus.shadow.slicing.api.PresetManager
import app.orcinus.shadow.slicing.api.PresetSettingsEditor
import app.orcinus.shadow.slicing.api.ProfileUpdater
import app.orcinus.shadow.slicing.api.SlicerEngine
import app.orcinus.shadow.slicing.api.TextureDisplacementEditor
import app.orcinus.shadow.slicing.api.Troubleshooting
import app.orcinus.shadow.slicing.api.bridgeValues
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Hosts a slicing engine in its own process, so a crash in native code ends
 * only that process. The app declares a subclass with `android:process` and
 * `foregroundServiceType="specialUse"`; UI code talks to it through
 * [RemoteSlicerEngine].
 *
 * While a job runs the service is started and in the foreground with a progress
 * notification, so slicing continues when the app leaves the screen. It stops
 * itself when the job ends.
 */
abstract class SlicerService<E> : Service()
    where E : SlicerEngine, E : PlateInspector, E : PresetManager, E : PresetSettingsEditor, E : AppConfigStore, E : LayerHeightEditor, E : EmbossEditor, E : PlateMeasurer, E : BrimEarsEditor, E : TextureDisplacementEditor, E : ProfileUpdater, E : Troubleshooting {
    private val engine: E by lazy { createEngine() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val jobLock = Any()
    private var activeJobId: SliceJobId? = null
    private lateinit var notifications: SliceNotifications

    /** Creates the engine hosted by this process; called once, on first use. */
    protected abstract fun createEngine(): E

    override fun onCreate() {
        super.onCreate()
        notifications = SliceNotifications(this, javaClass)
        // When the previous process died during a job and Android recreated the
        // bound service before the client dropped the binding, the service is
        // still marked foreground with that job's notification. A new process
        // never has a job.
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onBind(intent: Intent): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            intent.getStringExtra(EXTRA_JOB_ID)?.let { jobId ->
                scope.launch { engine.cancel(SliceJobId(jobId)) }
            }
        }
        synchronized(jobLock) {
            if (activeJobId == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private val binder = object : ISlicerService.Stub() {
        override fun status(): EngineStatusParcel = runBlocking { engine.status() }.toParcel()

        override fun describePlate(profiles: ProfilesParcel, directory: String): PlateDescriptionParcel =
            runBlocking { engine.describePlate(profiles.toProfiles(), ScenePath(directory)) }.toParcel()

        override fun inspect(model: ModelSourceParcel, profiles: ProfilesParcel, meshPath: String, plate: Array<PlacedModelParcel>): InspectionParcel =
            runBlocking { engine.inspect(model.toModelSource(), profiles.toProfiles(), ScenePath(meshPath), plate.toPlacedModels()) }.toParcel()

        override fun load(
            sources: Array<String>,
            profiles: ProfilesParcel,
            plate: Array<PlacedModelParcel>,
            prefix: String,
            answerIds: Array<String>,
            answers: BooleanArray,
            load: String,
            chosen: Boolean,
            stepMeshes: DoubleArray,
            askMulti: Boolean,
            textureAnswers: Array<String>,
            textureCounts: IntArray,
            textureFilaments: IntArray,
            progress: IModelLoadProgress?,
        ): ModelLoadParcel = runBlocking {
            engine.load(
                sources.map(::ModelPath),
                profiles.toProfiles(),
                plate.toPlacedModels(),
                ScenePath(prefix),
                answerIds.zip(answers.toList()).toMap(),
                ModelLoad.valueOf(load),
                chosen,
                stepMeshes.toStepMeshes(),
                askMulti,
                textureChoices(textureAnswers, textureCounts, textureFilaments),
            ) { percent, file ->
                try {
                    progress?.onProgress(percent, file)
                } catch (_: RemoteException) {
                    // The app is gone, and its dialog with it.
                }
            }
        }.toParcel()

        override fun cancelLoad() = engine.cancelLoad()

        override fun loadGcode(
            gcodePath: String,
            toolpathsPath: String,
            sliceInfoPath: String?,
            plateIndex: Int,
            plateCount: Int,
            applyBedType: Boolean,
        ): GcodeLoadParcel = runBlocking {
            engine.loadGcode(OutputPath(gcodePath), ScenePath(toolpathsPath), sliceInfoPath?.let(::ScenePath), plateIndex, plateCount, applyBedType)
        }.toParcel()

        override fun edit(
            plate: Array<PlacedModelParcel>,
            index: Int,
            edit: String,
            volume: Int,
            profiles: ProfilesParcel,
            prefix: String,
            answerIds: Array<String>,
            answers: BooleanArray,
            cut: CutParcel?,
        ): ModelLoadParcel = runBlocking {
            engine.edit(
                plate.toPlacedModels(),
                index,
                ObjectEdit.valueOf(edit),
                volume.takeIf { it >= 0 },
                profiles.toProfiles(),
                ScenePath(prefix),
                answerIds.zip(answers.toList()).toMap(),
                cut?.toCut(),
            )
        }.toParcel()

        override fun editObjects(
            plate: Array<PlacedModelParcel>,
            indexes: IntArray,
            edit: String,
            profiles: ProfilesParcel,
            prefix: String,
            answerIds: Array<String>,
            answers: BooleanArray,
            volumes: IntArray,
        ): ModelLoadParcel = runBlocking {
            engine.editObjects(
                plate.toPlacedModels(),
                indexes.toList(),
                ObjectEdit.valueOf(edit),
                profiles.toProfiles(),
                ScenePath(prefix),
                answerIds.zip(answers.toList()).toMap(),
                volumes.toList(),
            )
        }.toParcel()

        override fun beginCut(plateObject: PlacedModelParcel, instance: Int, profiles: ProfilesParcel): CutObjectParcel = runBlocking {
            engine.beginCut(arrayOf(plateObject).toPlacedModels().first(), instance, profiles.toProfiles())
        }.toParcel()

        override fun describeCutPlane(
            plane: DoubleArray,
            connectorValues: DoubleArray,
            connectorKinds: IntArray,
            snapSpace: Double,
            snapBulge: Double,
            dovetail: Boolean,
            groove: DoubleArray,
            preview: Boolean,
            meshPrefix: String,
            partsPlane: DoubleArray,
            parts: BooleanArray,
        ): CutPlaneParcel = runBlocking {
            engine.describeCutPlane(
                Transform3(plane.toList()),
                cutConnectors(connectorValues, connectorKinds),
                snapSpace,
                snapBulge,
                CutGroove.of(groove).takeIf { dovetail },
                preview,
                cutParts(partsPlane, parts),
                ScenePath(meshPrefix),
            )
        }.toParcel()

        override fun selectCutPart(
            partsPlane: DoubleArray,
            selected: BooleanArray,
            origin: DoubleArray,
            direction: DoubleArray,
            meshPrefix: String,
        ): CutPartsParcel = runBlocking {
            engine.selectCutPart(
                CutPartSelection(Transform3(partsPlane.toList()), selected.toList()),
                Vector3(origin[0], origin[1], origin[2]),
                Vector3(direction[0], direction[1], direction[2]),
                ScenePath(meshPrefix),
            )
        }.toParcel()

        override fun endCut() = runBlocking { engine.endCut() }

        override fun describeFonts(paths: Array<String>): Array<FontFaceParcel> =
            runBlocking { engine.describeFonts(paths.toList()) }.map { it.toParcel() }.toTypedArray()

        override fun createText(
            plate: Array<PlacedModelParcel>,
            placement: EmbossPlacementParcel,
            type: String,
            text: String,
            style: TextStyleParcel,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.createText(plate.toPlacedModels(), placement.toPlacement(), VolumeType.valueOf(type), text, style.toTextStyle(), profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun updateText(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volume: Int,
            text: String,
            style: TextStyleParcel,
            placement: DoubleArray?,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.updateText(
                plate.toPlacedModels(),
                index,
                volume,
                text,
                style.toTextStyle(),
                placement?.let { Transform3(it.toList()) },
                profiles.toProfiles(),
                ScenePath(prefix),
            )
        }.toParcel()

        override fun createSvg(
            plate: Array<PlacedModelParcel>,
            placement: EmbossPlacementParcel,
            type: String,
            svg: String,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.createSvg(plate.toPlacedModels(), placement.toPlacement(), VolumeType.valueOf(type), ModelPath(svg), profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun updateSvg(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volume: Int,
            depth: Double,
            useSurface: Boolean,
            svg: String?,
            placement: DoubleArray?,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.updateSvg(
                plate.toPlacedModels(),
                index,
                volume,
                depth,
                useSurface,
                svg?.let(::ModelPath),
                placement?.let { Transform3(it.toList()) },
                profiles.toProfiles(),
                ScenePath(prefix),
            )
        }.toParcel()

        override fun describeEmboss(plate: Array<PlacedModelParcel>, index: Int, volume: Int, profiles: ProfilesParcel): EmbossVolumeParcel =
            runBlocking { engine.describeEmboss(plate.toPlacedModels(), index, volume, profiles.toProfiles()) }.toParcel()

        override fun transformEmboss(
            plate: Array<PlacedModelParcel>,
            index: Int,
            instance: Int,
            volume: Int,
            rotate: Double,
            move: Double,
            cameraPosition: DoubleArray,
            cameraForward: DoubleArray,
            perspective: Boolean,
            keepUp: Boolean,
            scale: DoubleArray,
            mirror: Int,
            text: String,
            style: TextStyleParcel,
            reEmboss: Boolean,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            val transform = EmbossTransform(
                rotate = rotate,
                move = move,
                cameraPosition = cameraPosition.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) },
                cameraForward = cameraForward.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) },
                perspective = perspective,
                keepUp = keepUp,
                scale = scale.takeIf { it.size == 3 }?.let { Vector3(it[0], it[1], it[2]) },
                mirror = Axis.entries.getOrNull(mirror),
            )
            engine.transformEmboss(plate.toPlacedModels(), index, instance, volume, transform, text, style.toTextStyle(), reEmboss, profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun previewSvg(plate: Array<PlacedModelParcel>, index: Int, volume: Int, picture: String, maxSize: Int, profiles: ProfilesParcel): SvgPreviewParcel =
            runBlocking { engine.previewSvg(plate.toPlacedModels(), index, volume, ScenePath(picture), maxSize, profiles.toProfiles()) }.toParcel()

        override fun editSvgFile(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volume: Int,
            edit: String,
            path: String,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.editSvgFile(plate.toPlacedModels(), index, volume, SvgFileEdit.valueOf(edit), path, profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun renameTextStyle(
            plate: Array<PlacedModelParcel>,
            index: Int,
            oldName: String,
            newName: String,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.renameTextStyle(plate.toPlacedModels(), index, oldName, newName, profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun textStyles(): TextStylesParcel = runBlocking { engine.textStyles() }.toParcel()

        override fun storeTextStyles(styles: Array<TextStyleParcel>, active: Int): TextStylesParcel =
            runBlocking { engine.storeTextStyles(styles.map(TextStyleParcel::toTextStyle), active.takeIf { it >= 0 }) }.toParcel()

        override fun beginLayerEditing(plate: Array<PlacedModelParcel>, index: Int, profiles: ProfilesParcel, plateSettings: ModelSettingsParcel) =
            runBlocking { engine.begin(plate.toPlacedModels(), index, profiles.toProfiles(), plateSettings.toModelSettings()) }.toParcel()

        override fun editLayerHeights(action: String, z: Double, strength: Double, bandWidth: Double) =
            runBlocking { engine.edit(LayerHeightEdit.valueOf(action), z, strength, bandWidth) }.toParcel()

        override fun adaptiveLayerHeights(quality: Double) = runBlocking { engine.adaptive(quality) }.toParcel()

        override fun smoothLayerHeights(radius: Int, keepMin: Boolean) = runBlocking { engine.smooth(radius, keepMin) }.toParcel()

        override fun resetLayerHeights() = runBlocking { engine.reset() }.toParcel()

        override fun acceptLayerHeights() = runBlocking { engine.accept() }.toParcel()

        override fun endLayerEditing() = runBlocking { engine.end() }

        override fun beginMeasure(plate: Array<PlacedModelParcel>, volumes: IntArray, profiles: ProfilesParcel, assemblyView: Boolean) =
            runBlocking { engine.beginMeasure(plate.toPlacedModels(), volumes.toMeasuredVolumes(), profiles.toProfiles(), assemblyView) }.toParcel()

        override fun hoverMeasure(
            origin: DoubleArray,
            direction: DoubleArray,
            pointSelection: Boolean,
            onlySelectPlane: Boolean,
            sphereRadius: Double,
            assemblyMode: String?,
        ) = runBlocking { engine.hoverMeasure(measureRay(origin, direction, pointSelection, onlySelectPlane, sphereRadius, assemblyMode)) }.toParcel()

        override fun selectMeasure(
            origin: DoubleArray,
            direction: DoubleArray,
            pointSelection: Boolean,
            onlySelectPlane: Boolean,
            sphereRadius: Double,
            assemblyMode: String?,
        ) = runBlocking { engine.selectMeasure(measureRay(origin, direction, pointSelection, onlySelectPlane, sphereRadius, assemblyMode)) }.toParcel()

        override fun resetMeasure(reset: String) = runBlocking { engine.resetMeasure(MeasureReset.valueOf(reset)) }.toParcel()

        override fun scaleMeasure(plate: Array<PlacedModelParcel>, ratio: Double, profiles: ProfilesParcel, prefix: String) =
            runBlocking { engine.scaleMeasure(plate.toPlacedModels(), ratio, profiles.toProfiles(), ScenePath(prefix)) }.toParcel()

        override fun assembleMeasure(plate: Array<PlacedModelParcel>, action: String, values: DoubleArray, profiles: ProfilesParcel, prefix: String) =
            runBlocking {
                engine.assembleMeasure(plate.toPlacedModels(), AssemblyAction.valueOf(action), values.toList(), profiles.toProfiles(), ScenePath(prefix))
            }.toParcel()

        override fun endMeasure() = runBlocking { engine.endMeasure() }

        override fun beginBrimEars(plate: Array<PlacedModelParcel>, index: Int, instance: Int, profiles: ProfilesParcel) =
            runBlocking { engine.beginBrimEars(plate.toPlacedModels(), index, instance, profiles.toProfiles()) }.toParcel()

        override fun hitBrimEars(origin: DoubleArray, direction: DoubleArray, clippingPlane: DoubleArray): DoubleArray = runBlocking {
            engine.hitBrimEars(origin.toVector3(), direction.toVector3(), clippingPlaneOf(clippingPlane))?.let { hit -> listOf(hit.position, hit.ear).flatMap { listOf(it.x, it.y, it.z) }.toDoubleArray() }
                ?: DoubleArray(0)
        }

        override fun generateBrimEars(points: DoubleArray, maxAngle: Double, detectionRadius: Double, headRadius: Double): DoubleArray =
            runBlocking { with(BrimPoint) { engine.generateBrimEars(BrimPoint.of(points), maxAngle, detectionRadius, headRadius).values() } }

        override fun checkBrimEars(points: DoubleArray): IntArray = runBlocking { engine.checkBrimEars(BrimPoint.of(points)).toIntArray() }

        override fun endBrimEars() = runBlocking { engine.endBrimEars() }

        override fun saveProject(
            path: String,
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            plates: Array<ProjectPlateParcel>,
            projectInfo: String?,
            currentPlate: Int,
            sliced: String,
        ): String? = runBlocking {
            engine.saveProject(
                ScenePath(path),
                plate.toPlacedModels(),
                profiles.toProfiles(),
                plates.map { it.toProjectPlate() },
                projectInfo?.let(::ScenePath),
                currentPlate,
                SlicedPlates.valueOf(sliced),
            )
        }.let { outcome -> (outcome as? ProjectSaveOutcome.Failure)?.message }

        override fun exportMesh(
            plate: Array<PlacedModelParcel>,
            index: Int,
            format: String,
            profiles: ProfilesParcel,
            path: String,
        ): MeshExportParcel = runBlocking {
            engine.exportMesh(plate.toPlacedModels(), index, MeshFormat.valueOf(format), profiles.toProfiles(), ScenePath(path))
        }.let { outcome ->
            MeshExportParcel().also {
                when (outcome) {
                    is MeshExportOutcome.Failure -> it.error = outcome.message
                    is MeshExportOutcome.Success -> it.warning = outcome.warning
                }
            }
        }

        override fun exportMeshes(
            plate: Array<PlacedModelParcel>,
            objects: IntArray,
            instances: IntArray,
            multi: Boolean,
            format: String,
            profiles: ProfilesParcel,
            path: String,
        ): MeshExportParcel = runBlocking {
            val copies = objects.indices.map { SelectedCopy(objects[it], instances.getOrElse(it) { -1 }) }
            engine.exportMeshes(plate.toPlacedModels(), copies, multi, MeshFormat.valueOf(format), profiles.toProfiles(), ScenePath(path))
        }.let { outcome ->
            MeshExportParcel().also {
                when (outcome) {
                    is MeshExportOutcome.Failure -> it.error = outcome.message
                    is MeshExportOutcome.Success -> {
                        it.warning = outcome.warning
                        it.names = outcome.files.map(ExportedMesh::name).toTypedArray()
                        it.paths = outcome.files.map { file -> file.path.value }.toTypedArray()
                    }
                }
            }
        }

        override fun simplifyVolume(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volume: Int,
            useCount: Boolean,
            wantedCount: Int,
            decimateRatio: Float,
            maxError: Float,
            profiles: ProfilesParcel,
            path: String,
        ): SimplifyParcel = runBlocking {
            engine.simplifyVolume(
                plate.toPlacedModels(),
                index,
                volume,
                SimplifyConfig(useCount, decimateRatio, wantedCount, maxError),
                profiles.toProfiles(),
                ScenePath(path),
            )
        }.let { outcome ->
            SimplifyParcel().also {
                when (outcome) {
                    is SimplifyOutcome.Failure -> it.error = outcome.message
                    is SimplifyOutcome.Success -> {
                        it.triangles = outcome.triangles
                        it.original = outcome.original
                    }
                }
            }
        }

        override fun setVolumeType(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volume: Int,
            type: String,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.setVolumeType(plate.toPlacedModels(), index, volume, VolumeType.valueOf(type), profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun applySimplify(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volume: Int,
            useCount: Boolean,
            wantedCount: Int,
            decimateRatio: Float,
            maxError: Float,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.applySimplify(
                plate.toPlacedModels(),
                index,
                volume,
                SimplifyConfig(useCount, decimateRatio, wantedCount, maxError),
                profiles.toProfiles(),
                ScenePath(prefix),
            )
        }.toParcel()

        override fun replaceVolume(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volume: Int,
            source: String,
            profiles: ProfilesParcel,
            prefix: String,
            stepMesh: DoubleArray?,
        ): ModelLoadParcel = runBlocking {
            engine.replaceVolume(plate.toPlacedModels(), index, volume, ModelPath(source), profiles.toProfiles(), ScenePath(prefix), stepMesh?.toStepMeshOptions())
        }.toParcel()

        override fun placeVolume(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volume: Int,
            matrix: DoubleArray,
            manipulation: String,
            profiles: ProfilesParcel,
            prefix: String,
            inAssembly: Boolean,
        ): ModelLoadParcel = runBlocking {
            engine.placeVolume(
                plate.toPlacedModels(),
                index,
                volume,
                Transform3(matrix.toList()),
                VolumeManipulation.valueOf(manipulation),
                profiles.toProfiles(),
                ScenePath(prefix),
                inAssembly,
            )
        }.toParcel()

        override fun meshBoolean(
            plate: Array<PlacedModelParcel>,
            index: Int,
            source: Int,
            tool: Int,
            operation: String,
            deleteInput: Boolean,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.meshBoolean(
                plate.toPlacedModels(),
                index,
                source,
                tool,
                MeshBooleanOperation.valueOf(operation),
                deleteInput,
                profiles.toProfiles(),
                ScenePath(prefix),
            )
        }.toParcel()

        override fun moveVolume(
            plate: Array<PlacedModelParcel>,
            index: Int,
            from: Int,
            to: Int,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.moveVolume(plate.toPlacedModels(), index, from, to, profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun reloadVolumes(
            plate: Array<PlacedModelParcel>,
            index: Int,
            volumes: IntArray,
            source: String,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.reloadVolumes(
                plate.toPlacedModels(),
                index,
                volumes.toList(),
                ModelPath(source),
                profiles.toProfiles(),
                ScenePath(prefix),
            )
        }.toParcel()

        override fun loadVolume(
            plate: Array<PlacedModelParcel>,
            index: Int,
            source: String,
            name: String,
            type: String,
            profiles: ProfilesParcel,
            prefix: String,
            stepMesh: DoubleArray?,
        ): ModelLoadParcel = runBlocking {
            engine.loadVolume(
                plate.toPlacedModels(),
                index,
                ModelPath(source),
                name,
                VolumeType.valueOf(type),
                profiles.toProfiles(),
                ScenePath(prefix),
                stepMesh?.toStepMeshOptions(),
            )
        }.toParcel()

        override fun stepTriangleCount(source: String, linear: Double, angle: Double): Long =
            runBlocking { engine.stepTriangleCount(ModelPath(source), linear, angle) }

        override fun stopStepTriangleCount() = runBlocking { engine.stopStepTriangleCount() }

        override fun releaseStepFile() = runBlocking { engine.releaseStepFile() }

        override fun texturePainting(
            source: String,
            colorCount: Int,
            smooth: Int,
            repair: String,
            prefix: String,
            progress: IModelLoadProgress?,
        ): TexturePaintingParcel = runBlocking {
            engine.texturePainting(
                ModelPath(source),
                TexturePaintingRequest(colorCount, smooth, TextureMeshRepair.valueOf(repair)),
                ScenePath(prefix),
            ) { percent ->
                try {
                    progress?.onProgress(percent, source)
                } catch (_: RemoteException) {
                    // The app is gone, and its dialog with it.
                }
            }
        }.toParcel()

        override fun cancelTexturePainting() = engine.cancelTexturePainting()

        override fun releaseTextures() = runBlocking { engine.releaseTextures() }

        override fun textureDisplacement(plateObject: PlacedModelParcel, profiles: ProfilesParcel, prefix: String): TextureDisplacementStateParcel =
            runBlocking { engine.textureDisplacement(arrayOf(plateObject).toPlacedModels().first(), profiles.toProfiles(), ScenePath(prefix)) }.toParcel()

        override fun editTextureDisplacement(
            plateObject: PlacedModelParcel,
            edit: TextureLayerEditParcel,
            profiles: ProfilesParcel,
            prefix: String,
        ): TextureDisplacementStateParcel = runBlocking {
            engine.editTextureDisplacement(arrayOf(plateObject).toPlacedModels().first(), edit.toEdit(), profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun previewTextureDisplacement(
            plateObject: PlacedModelParcel,
            profiles: ProfilesParcel,
            prefix: String,
            progress: IModelLoadProgress?,
            job: TextureJobParcel,
        ): TextureDisplacementPreviewParcel = runBlocking {
            engine.previewTextureDisplacement(arrayOf(plateObject).toPlacedModels().first(), profiles.toProfiles(), ScenePath(prefix), { percent ->
                try {
                    progress?.onProgress(percent, "")
                } catch (_: RemoteException) {
                    // The app is gone, and its tool with it.
                }
            }, job.toJob())
        }.toParcel()

        override fun bakeTextureDisplacement(
            plate: Array<PlacedModelParcel>,
            index: Int,
            profiles: ProfilesParcel,
            prefix: String,
            progress: IModelLoadProgress?,
            job: TextureJobParcel,
        ): ModelLoadParcel = runBlocking {
            engine.bakeTextureDisplacement(plate.toPlacedModels(), index, profiles.toProfiles(), ScenePath(prefix), { percent ->
                try {
                    progress?.onProgress(percent, "")
                } catch (_: RemoteException) {
                    // The app is gone, and its tool with it.
                }
            }, job.toJob())
        }.toParcel()

        override fun cancelTextureDisplacement() = engine.cancelTextureDisplacement()

        override fun textureLibrary(): Array<TextureLibraryEntryParcel> =
            runBlocking { engine.textureLibrary() }.map { it.toParcel() }.toTypedArray()

        override fun importTexture(source: String, name: String): TextureImportParcel = runBlocking { engine.importTexture(source, name) }.toParcel()

        override fun removeUserTexture(path: String): String? = runBlocking { engine.removeUserTexture(path) }

        override fun addPrimitive(
            plate: Array<PlacedModelParcel>,
            shape: String,
            name: String,
            profiles: ProfilesParcel,
            prefix: String,
            size: DoubleArray,
        ): ModelLoadParcel = runBlocking {
            engine.addPrimitive(plate.toPlacedModels(), shape, name, profiles.toProfiles(), ScenePath(prefix), size.toList())
        }.toParcel()

        override fun handyModel(file: String): String? = runBlocking { engine.handyModel(file) }?.value

        override fun prepareCalibration(params: CalibrationParcel, profiles: ProfilesParcel, prefix: String): ModelLoadParcel = runBlocking {
            engine.prepareCalibration(params.toCalibrationParams(), profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun describeCalibrationPrinter(profiles: ProfilesParcel): CalibrationPrinterParcel = runBlocking {
            engine.describeCalibrationPrinter(profiles.toProfiles())
        }.toParcel()

        override fun prepareFlowRateCalibration(
            linear: Boolean,
            pass: Int,
            topSurfacePattern: String,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.prepareFlowRateCalibration(FlowRateCalibration(linear, pass, topSurfacePattern), profiles.toProfiles(), ScenePath(prefix))
        }.toParcel()

        override fun pasteVolumes(
            plate: Array<PlacedModelParcel>,
            index: Int,
            instance: Int,
            source: PlacedModelParcel,
            volumes: IntArray,
            sameInputFile: Boolean,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.pasteVolumes(
                plate.toPlacedModels(),
                index,
                instance,
                arrayOf(source).toPlacedModels().single(),
                volumes.toList(),
                sameInputFile,
                profiles.toProfiles(),
                ScenePath(prefix),
            )
        }.toParcel()

        override fun copy(
            plate: Array<PlacedModelParcel>,
            sources: Array<PlacedModelParcel>,
            count: Int,
            placement: String,
            profiles: ProfilesParcel,
            prefix: String,
        ): ModelLoadParcel = runBlocking {
            engine.copy(
                plate.toPlacedModels(),
                sources.toPlacedModels(),
                count,
                CopyPlacement.valueOf(placement),
                profiles.toProfiles(),
                ScenePath(prefix),
            )
        }.toParcel()

        override fun place(
            plateObject: PlacedModelParcel,
            profiles: ProfilesParcel,
            previous: DoubleArray,
            placement: DoubleArray,
            autoDrop: Boolean,
            manipulation: String,
            faceNormal: DoubleArray?,
            instance: Int,
        ): PlacementParcel = runBlocking {
            engine.place(
                arrayOf(plateObject).toPlacedModels().first(),
                profiles.toProfiles(),
                Transform3(previous.toList()),
                Transform3(placement.toList()),
                autoDrop,
                manipulationOf(manipulation, faceNormal),
                instance,
            )
        }.toPlacementParcel()

        override fun placeObjects(
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            manipulation: String,
            selected: Array<String>,
            arrangeSettings: ArrangeSettingsParcel?,
            instance: Int,
            lockedPlates: IntArray,
            plateSettings: Array<ModelSettingsParcel>,
            job: Long,
            progress: IPlacementProgress?,
        ): PlateInspectionParcel = runBlocking {
            engine.placeObjects(
                plate.toPlacedModels(),
                profiles.toProfiles(),
                plateManipulationOf(manipulation, selected, arrangeSettings, instance, lockedPlates, plateSettings.map { it.toModelSettings() }),
                job,
            ) { told ->
                try {
                    progress?.onProgress(told.job.ordinal, told.percent, told.name)
                } catch (_: RemoteException) {
                    // The app is gone, and its notification with it.
                }
            }
        }.toParcel()

        override fun cancelPlacement(job: Long) = engine.cancelPlacement(job)

        override fun updateFlushVolumes(
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            plateSettings: ModelSettingsParcel,
            change: String,
            index: Int,
        ): FlushVolumesParcel = runBlocking {
            engine.updateFlushVolumes(
                plate.toPlacedModels(),
                profiles.toProfiles(),
                plateSettings.toModelSettings(),
                FlushVolumesChange.valueOf(change),
                index,
            )
        }.toParcel()

        override fun describeFlushVolumes(
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            plateSettings: ModelSettingsParcel,
        ): FlushVolumesParcel = runBlocking {
            engine.describeFlushVolumes(plate.toPlacedModels(), profiles.toProfiles(), plateSettings.toModelSettings())
        }.toParcel()

        override fun paintedColors(plateObject: PlacedModelParcel, profiles: ProfilesParcel, meshPrefix: String): PaintingParcel = runBlocking {
            engine.paintedColors(arrayOf(plateObject).toPlacedModels().first(), profiles.toProfiles(), ScenePath(meshPrefix))
        }.toParcel()

        override fun shiftPaintedFilaments(
            plateObject: PlacedModelParcel,
            firstFilament: Int,
            profiles: ProfilesParcel,
            outputPrefix: String,
        ): PaintingParcel = runBlocking {
            engine.shiftPaintedFilaments(arrayOf(plateObject).toPlacedModels().first(), firstFilament, profiles.toProfiles(), ScenePath(outputPrefix))
        }.toParcel()

        override fun renumberPaintedFilaments(
            plateObject: PlacedModelParcel,
            filamentCount: Int,
            deletedFilament: Int,
            replaceFilament: Int,
            profiles: ProfilesParcel,
            outputPrefix: String,
        ): PaintingParcel = runBlocking {
            engine.renumberPaintedFilaments(
                arrayOf(plateObject).toPlacedModels().first(),
                filamentCount,
                deletedFilament,
                replaceFilament,
                profiles.toProfiles(),
                ScenePath(outputPrefix),
            )
        }.toParcel()

        override fun beginPainting(
            plateObject: PlacedModelParcel,
            kind: String,
            profiles: ProfilesParcel,
            meshPrefix: String,
            instance: Int,
            assemblyView: Boolean,
            explosionRatio: Double,
            textureSlot: Int,
        ): PaintingParcel = runBlocking {
            engine.beginPainting(
                plateObject = arrayOf(plateObject).toPlacedModels().first(),
                kind = PaintKind.valueOf(kind),
                profiles = profiles.toProfiles(),
                meshPrefix = ScenePath(meshPrefix),
                placement = PaintPlacement(instance, assemblyView, explosionRatio, textureSlot),
            )
        }.toParcel()

        override fun fuzzySkinDisabled(plateObject: PlacedModelParcel, profiles: ProfilesParcel): Boolean = runBlocking {
            engine.fuzzySkinDisabled(arrayOf(plateObject).toPlacedModels().first(), profiles.toProfiles())
        }

        override fun assemblySection(
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            plane: DoubleArray,
            explosionRatio: Double,
            meshPath: String,
        ): String? = runBlocking {
            engine.assemblySection(
                plate = plate.toPlacedModels(),
                profiles = profiles.toProfiles(),
                normal = Vector3(plane[0], plane[1], plane[2]),
                offset = plane[3],
                explosionRatio = explosionRatio,
                meshPath = ScenePath(meshPath),
            )?.value
        }

        override fun paintStroke(
            origin: DoubleArray,
            direction: DoubleArray,
            path: DoubleArray,
            state: Int,
            radius: Double,
            tool: String,
            angle: Double,
            overhangAngle: Double,
            starts: Boolean,
            cursorHeight: Double,
            clippingPlane: DoubleArray,
            sinkingLimit: Boolean,
            meshPrefix: String,
        ): PaintingParcel = runBlocking {
            engine.paint(
                PaintStroke(
                    origin = Vector3(origin[0], origin[1], origin[2]),
                    direction = Vector3(direction[0], direction[1], direction[2]),
                    path = paintRaysOf(path),
                    state = state,
                    radius = radius,
                    tool = PaintTool.valueOf(tool),
                    angle = angle,
                    overhangAngle = overhangAngle,
                    startsStroke = starts,
                    cursorHeight = cursorHeight,
                    clipping = clippingPlaneOf(clippingPlane),
                    sinkingLimit = sinkingLimit,
                ),
                ScenePath(meshPrefix),
            )
        }.toParcel()

        override fun paintingSection(
            plateObject: PlacedModelParcel,
            profiles: ProfilesParcel,
            placement: DoubleArray,
            plane: DoubleArray,
            meshPath: String,
        ): String? = runBlocking {
            val clipping = clippingPlaneOf(plane) ?: return@runBlocking null
            engine.paintingSection(arrayOf(plateObject).toPlacedModels().first(), profiles.toProfiles(), Transform3(placement.toList()), clipping, ScenePath(meshPath))
                ?.value
        }

        override fun sectionViewCut(
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            plane: DoubleArray,
            meshPath: String,
        ): String? = runBlocking {
            val clipping = clippingPlaneOf(plane) ?: return@runBlocking null
            engine.sectionViewCut(plate.toPlacedModels(), profiles.toProfiles(), clipping, ScenePath(meshPath))?.value
        }

        override fun undoPainting(meshPrefix: String): PaintingParcel = runBlocking { engine.undoPainting(ScenePath(meshPrefix)) }.toParcel()

        override fun redoPainting(meshPrefix: String): PaintingParcel = runBlocking { engine.redoPainting(ScenePath(meshPrefix)) }.toParcel()

        override fun clearPainting(meshPrefix: String): PaintingParcel = runBlocking { engine.clearPainting(ScenePath(meshPrefix)) }.toParcel()

        override fun remapPainting(remap: IntArray, meshPrefix: String): PaintingParcel =
            runBlocking { engine.remapPainting(remap.toList(), ScenePath(meshPrefix)) }.toParcel()

        override fun setGapFill(gapArea: Double, meshPrefix: String): PaintingParcel = runBlocking {
            engine.setGapFill(gapArea.takeIf { it >= 0.0 }, ScenePath(meshPrefix))
        }.toParcel()

        override fun fillGaps(meshPrefix: String): PaintingParcel = runBlocking { engine.fillGaps(ScenePath(meshPrefix)) }.toParcel()

        override fun endPainting(): PaintingParcel = runBlocking { engine.endPainting() }.toParcel()

        override fun describeWipeTower(
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            plateSettings: ModelSettingsParcel,
        ): WipeTowerParcel = runBlocking {
            engine.describeWipeTower(plate.toPlacedModels(), profiles.toProfiles(), plateSettings.toModelSettings())
        }.toParcel()

        override fun ensureBeltPurgeTower(
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            plateSettings: ModelSettingsParcel,
            signatures: LongArray,
            prefix: String,
        ): BeltPurgeTowerParcel = runBlocking {
            engine.ensureBeltPurgeTower(plate.toPlacedModels(), profiles.toProfiles(), plateSettings.toModelSettings(), signatures.toList(), ScenePath(prefix))
        }.toParcel()

        override fun flatteningPlanes(plateObject: PlacedModelParcel, profiles: ProfilesParcel, placement: DoubleArray): FlatteningPlanesParcel =
            runBlocking {
                engine.flatteningPlanes(arrayOf(plateObject).toPlacedModels().first(), profiles.toProfiles(), Transform3(placement.toList()))
            }.toParcel()

        override fun describeVolume(plateObject: PlacedModelParcel, profiles: ProfilesParcel, placement: DoubleArray, volume: Int): VolumeDescriptionParcel =
            runBlocking {
                engine.describeVolume(arrayOf(plateObject).toPlacedModels().first(), profiles.toProfiles(), Transform3(placement.toList()), volume)
            }.toParcel()

        override fun addObjectPart(
            plateObject: PlacedModelParcel,
            shape: String,
            type: String,
            profiles: ProfilesParcel,
            meshPath: String,
            size: DoubleArray,
        ): InspectionParcel = runBlocking {
            engine.addPart(
                arrayOf(plateObject).toPlacedModels().first(),
                shape,
                VolumeType.valueOf(type),
                profiles.toProfiles(),
                ScenePath(meshPath),
                size.toList(),
            )
        }.toParcel()

        override fun presets(): PresetsParcel = runBlocking { engine.presets() }.toParcel()

        override fun dirtyPresets(): DirtyPresetsParcel = runBlocking { engine.dirtyPresets() }.toParcel()

        override fun discardPresetChanges(): PresetsParcel = runBlocking { engine.discardPresetChanges() }.toParcel()

        override fun profileUpdateRequest(startup: Boolean): Array<String> = runBlocking {
            engine.profileUpdateRequest(startup).let { arrayOf(if (it.enabled) "1" else "", it.vendor, it.url) }
        }

        override fun profileUpdateAnswer(vendor: String, status: Int, body: String, error: String): Array<String> = runBlocking {
            engine.profileUpdateAnswer(vendor, ProfileCheckAnswer(status, body, error))?.let { arrayOf(it.url, it.path) } ?: emptyArray()
        }

        override fun cacheProfileUpdate(vendor: String): Boolean = runBlocking { engine.cacheProfileUpdate(vendor) }

        override fun profileUpdates(): Array<String> = runBlocking {
            engine.profileUpdates().flatMap { listOf(it.vendor, it.version, it.changelog, if (it.forced) "1" else "") }.toTypedArray()
        }

        override fun performProfileUpdates(): Boolean = runBlocking { engine.performProfileUpdates() }

        override fun reloadSystemPresets(): PresetsParcel = runBlocking { engine.reloadSystemPresets() }.toParcel()

        override fun selectBedType(value: String): PresetsParcel = runBlocking { engine.selectBedType(value) }.toParcel()

        override fun selectNozzleVolumeType(extruder: Int, volumeType: Int): PresetsParcel =
            runBlocking { engine.selectNozzleVolumeType(extruder, volumeType) }.toParcel()

        override fun setExtruderAmsCount(extruder: Int, ams4: Int, ams1: Int): PresetsParcel =
            runBlocking { engine.setExtruderAmsCount(extruder, ams4, ams1) }.toParcel()

        override fun resetProjectPresets(keep: Boolean, untickedKinds: Array<String>, untickedIds: Array<String>): PresetsParcel =
            runBlocking { engine.resetProjectPresets(if (keep) untickedOf(untickedKinds, untickedIds) else null) }.toParcel()

        override fun updateSavedPresets() = runBlocking { engine.updateSavedPresets() }

        override fun selectPreset(kind: String, value: String, answers: Array<PresetChangeAnswerParcel>): PresetsParcel =
            runBlocking { engine.selectPreset(presetChoiceOf(kind, value), answers.toAnswers()) }.toParcel()

        override fun setupPrinters(): SetupPrintersParcel = runBlocking { engine.setupPrinters() }.toParcel()

        override fun setupFilaments(models: Array<String>): SetupFilamentsParcel =
            runBlocking { engine.setupFilaments(models.toList()) }.toParcel()

        override fun applySetup(
            models: Array<String>,
            filaments: Array<String>,
            keepChanges: Boolean,
            untickedKinds: Array<String>,
            untickedIds: Array<String>,
        ): PresetsParcel = runBlocking { engine.applySetup(models.toList(), filaments.toList(), keepChanges, untickedOf(untickedKinds, untickedIds)) }.toParcel()

        /** The changes a project's UnsavedChangesDialog left unticked, by the PresetKind named beside each. */
        private fun untickedOf(kinds: Array<String>, ids: Array<String>): Map<PresetKind, List<String>> =
            kinds.zip(ids).groupBy({ PresetKind.valueOf(it.first) }, { it.second })

        override fun setupChangesInstallation(models: Array<String>, filaments: Array<String>): Boolean =
            runBlocking { engine.setupChangesInstallation(models.toList(), filaments.toList()) }

        override fun applyDefaultSetup(): PresetsParcel = runBlocking { engine.applyDefaultSetup() }.toParcel()

        override fun settingsTab(kind: String): SettingsTabParcel = runBlocking { engine.settingsTab(PresetKind.valueOf(kind)) }.toParcel()

        override fun settings(
            kind: String,
            page: String,
            answerIds: Array<String>,
            answers: BooleanArray,
            models: Array<ModelSettingsParcel>?,
            plate: ModelSettingsParcel?,
            parent: ModelSettingsParcel?,
        ): PresetSettingsParcel =
            runBlocking { engine.settings(PresetKind.valueOf(kind), page, answersOf(answerIds, answers), modelRequestOf(models, plate, parent)) }.toParcel()

        override fun changeSetting(
            kind: String,
            page: String,
            id: String,
            text: String,
            answerIds: Array<String>,
            answers: BooleanArray,
            models: Array<ModelSettingsParcel>?,
            plate: ModelSettingsParcel?,
            parent: ModelSettingsParcel?,
        ): PresetSettingsParcel = runBlocking {
            engine.changeSetting(PresetKind.valueOf(kind), page, id, text, answersOf(answerIds, answers), modelRequestOf(models, plate, parent))
        }.toParcel()

        override fun pasteModelSettings(
            clipboard: ModelSettingsParcel,
            target: ModelSettingsParcel,
            parent: ModelSettingsParcel?,
        ): ModelSettingsOutcomeParcel = runBlocking {
            engine.pasteModelSettings(clipboard.toModelSettings(), target.toModelSettings(), parent?.toModelSettings())
        }.let { outcome ->
            ModelSettingsOutcomeParcel().also {
                when (outcome) {
                    is ModelSettingsOutcome.Failure -> it.error = outcome.message
                    is ModelSettingsOutcome.Success -> it.settings = outcome.settings.toParcel()
                }
            }
        }

        override fun defaultLayerConfig(objectSettings: ModelSettingsParcel): ModelSettingsOutcomeParcel = runBlocking {
            engine.defaultLayerConfig(objectSettings.toModelSettings())
        }.let { outcome ->
            ModelSettingsOutcomeParcel().also {
                when (outcome) {
                    is ModelSettingsOutcome.Failure -> it.error = outcome.message
                    is ModelSettingsOutcome.Success -> it.settings = outcome.settings.toParcel()
                }
            }
        }

        override fun resetSettings(
            kind: String,
            page: String,
            ids: Array<String>,
            answerIds: Array<String>,
            answers: BooleanArray,
            models: Array<ModelSettingsParcel>?,
            plate: ModelSettingsParcel?,
            parent: ModelSettingsParcel?,
        ): PresetSettingsParcel = runBlocking {
            engine.resetSettings(PresetKind.valueOf(kind), page, ids.toList(), answersOf(answerIds, answers), modelRequestOf(models, plate, parent))
        }.toParcel()

        override fun setSettingOverride(
            kind: String,
            page: String,
            id: String,
            enabled: Boolean,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetSettingsParcel =
            runBlocking { engine.setSettingOverride(PresetKind.valueOf(kind), page, id, enabled, answersOf(answerIds, answers)) }.toParcel()

        override fun setCompatiblePresets(
            kind: String,
            page: String,
            key: String,
            presets: Array<String>,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetSettingsParcel = runBlocking {
            engine.setCompatiblePresets(PresetKind.valueOf(kind), page, key, presets.toList(), answersOf(answerIds, answers))
        }.toParcel()

        override fun addFilament(color: String?, preset: String?): PresetsParcel = runBlocking { engine.addFilament(color, preset) }.toParcel()

        override fun removeFilament(index: Int): PresetsParcel = runBlocking { engine.removeFilament(index) }.toParcel()

        override fun finishFilamentEdit() = runBlocking { engine.finishFilamentEdit() }

        override fun takeConfigCorrupted(): Boolean = runBlocking { engine.takeConfigCorrupted() }

        override fun profilesOverview(): Array<String> = runBlocking { engine.profilesOverview()?.bridgeValues().orEmpty().toTypedArray() }

        override fun cleanSystemProfiles(): Boolean = runBlocking { engine.cleanSystemProfiles() }

        override fun selectFilament(index: Int, name: String, action: String): PresetsParcel =
            runBlocking { engine.selectFilament(index, ProfileId(name), PresetChangeAction.valueOf(action)) }.toParcel()

        override fun setFilamentColor(index: Int, colors: Array<String>, gradient: Boolean): PresetsParcel =
            runBlocking { engine.setFilamentColor(index, colors.toList(), gradient) }.toParcel()

        override fun addMixedFilament(mix: MixedFilamentParcel): PresetsParcel = runBlocking { engine.addMixedFilament(mix.toMix()) }.toParcel()

        override fun editMixedFilament(slot: Int, mix: MixedFilamentParcel): PresetsParcel =
            runBlocking { engine.editMixedFilament(slot, mix.toMix()) }.toParcel()

        override fun previewMixedFilament(mix: MixedFilamentParcel): MixedFilamentPreviewParcel? =
            runBlocking { engine.previewMixedFilament(mix.toMix()) }?.toParcel()

        override fun filamentColorCodes(index: Int): FilamentColorCodesParcel = runBlocking { engine.filamentColorCodes(index) }.toParcel()

        override fun decomposeColor(slot: Int, target: String, preferredType: String): ColorDecompositionParcel? =
            runBlocking { engine.decomposeColor(slot, target, preferredType) }?.toParcel()

        override fun standardRecipes(colors: Array<String>, mode: Int): Array<StandardRecipeParcel>? =
            runBlocking { engine.standardRecipes(colors.toList(), ColorDecomposeMode.entries.getOrElse(mode) { ColorDecomposeMode.CMYW }) }
                ?.map { it.toParcel() }
                ?.toTypedArray()

        override fun printerConnection(): PrinterConnectionParcel = runBlocking { engine.printerConnection() }.toParcel()

        override fun savePrinterConnection(keys: Array<String>, values: Array<String>, name: String): PresetSettingsParcel =
            runBlocking { engine.savePrinterConnection(ModelSettings(keys.indices.filter { it < values.size }.associate { keys[it] to values[it] }), name) }
                .toParcel()

        override fun importPresets(paths: Array<String>, answerPresets: Array<String>, answers: LongArray): ConfigTransferParcel =
            runBlocking {
                engine.importPresets(
                    paths.toList(),
                    answerPresets.mapIndexed { index, preset ->
                        preset to ConfigOverwriteAnswer.entries[answers.getOrElse(index) { 0 }.toInt()]
                    }.toMap(),
                )
            }.toParcel()

        override fun createFilamentOptions(type: String, baseFilament: String): CreateFilamentOptionsParcel =
            runBlocking { engine.createFilamentOptions(type, baseFilament) }.toParcel()

        override fun createFilament(
            vendor: String,
            customVendor: Boolean,
            type: String,
            serial: String,
            printers: Array<String>,
            presets: Array<String>,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetCreationParcel = runBlocking {
            engine.createFilament(
                CreateFilamentRequest(
                    vendor = vendor,
                    customVendor = customVendor,
                    type = type,
                    serial = serial,
                    presets = printers.mapIndexedNotNull { index, printer ->
                        presets.getOrNull(index)?.let { FilamentPresetChoice(printer, it) }
                    },
                ),
                answersOf(answerIds, answers),
            )
        }.toParcel()

        override fun createPrinterOptions(request: CreatePrinterRequestParcel): CreatePrinterOptionsParcel =
            runBlocking { engine.createPrinterOptions(request.toCreatePrinterRequest()) }.toParcel()

        override fun checkPrinterPage(request: CreatePrinterRequestParcel, answerIds: Array<String>, answers: BooleanArray): PresetCreationParcel =
            runBlocking { engine.checkPrinterPage(request.toCreatePrinterRequest(), answersOf(answerIds, answers)) }.toParcel()

        override fun createPrinter(request: CreatePrinterRequestParcel, answerIds: Array<String>, answers: BooleanArray): PresetCreationParcel =
            runBlocking { engine.createPrinter(request.toCreatePrinterRequest(), answersOf(answerIds, answers)) }.toParcel()

        override fun customFilaments(): CustomFilamentsParcel = runBlocking { engine.customFilaments() }.toParcel()

        override fun filamentPresets(filamentId: String): FilamentPresetsParcel =
            runBlocking { engine.filamentPresets(filamentId) }.toParcel()

        override fun deleteFilamentPreset(preset: String, answerIds: Array<String>, answers: BooleanArray): PresetCreationParcel =
            runBlocking { engine.deleteFilamentPreset(preset, answersOf(answerIds, answers)) }.toParcel()

        override fun deleteFilament(filamentId: String, answerIds: Array<String>, answers: BooleanArray): PresetCreationParcel =
            runBlocking { engine.deleteFilament(filamentId, answersOf(answerIds, answers)) }.toParcel()

        override fun filamentPresetSources(filamentId: String): FilamentPresetsParcel =
            runBlocking { engine.filamentPresetSources(filamentId) }.toParcel()

        override fun addFilamentPreset(
            filamentId: String,
            printer: String,
            preset: String,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetCreationParcel = runBlocking { engine.addFilamentPreset(filamentId, printer, preset, answersOf(answerIds, answers)) }.toParcel()

        override fun configExportOptions(kind: String): ConfigExportOptionsParcel =
            runBlocking { engine.configExportOptions(ConfigExportKind.valueOf(kind)) }.toParcel()

        override fun exportConfigs(kind: String, names: Array<String>, directory: String): ConfigTransferParcel =
            runBlocking { engine.exportConfigs(ConfigExportKind.valueOf(kind), names.toList(), directory) }.toParcel()

        override fun presetBundles(): PresetBundlesParcel = runBlocking { engine.presetBundles() }.toParcel()

        override fun deletePresetBundle(id: String): PresetBundlesParcel = runBlocking { engine.deletePresetBundle(id) }.toParcel()

        override fun comparePresets(left: Array<String>, right: Array<String>, showAll: Boolean): PresetComparisonParcel =
            runBlocking { engine.comparePresets(left.toCompared(), right.toCompared(), showAll) }.toParcel()

        /** The order the service passes the presets of a side in. */
        private fun Array<String>.toCompared() = ComparedPresets(
            printer = getOrElse(0) { "" },
            print = getOrElse(1) { "" },
            filament = getOrElse(2) { "" },
        )

        override fun transferPresetOptions(kind: String, from: String, to: String, options: Array<String>): PresetsParcel =
            runBlocking { engine.transferPresetOptions(PresetKind.valueOf(kind), from, to, options.toList()) }.toParcel()

        override fun searchCatalog(): SearchCatalogParcel = runBlocking { engine.searchCatalog() }.toParcel()

        override fun gcodePlaceholders(kind: String, key: String): GcodePlaceholdersParcel =
            runBlocking { engine.gcodePlaceholders(PresetKind.valueOf(kind), key) }.toParcel()

        override fun gcodePlaceholder(key: String, presets: Boolean): GcodePlaceholderInfoParcel =
            runBlocking { engine.gcodePlaceholder(key, presets) }.toParcel()

        override fun editCustomGcode(
            kind: String,
            page: String,
            key: String,
            value: String,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetSettingsParcel = runBlocking {
            engine.editCustomGcode(PresetKind.valueOf(kind), page, key, value, answersOf(answerIds, answers))
        }.toParcel()

        override fun setRammingParameters(
            kind: String,
            page: String,
            parameters: String,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetSettingsParcel = runBlocking {
            engine.setRammingParameters(PresetKind.valueOf(kind), page, parameters, answersOf(answerIds, answers))
        }.toParcel()

        override fun setImexModes(
            kind: String,
            page: String,
            names: Array<String>,
            tools: Array<String>,
            gcodes: Array<String>,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetSettingsParcel = runBlocking {
            engine.setImexModes(PresetKind.valueOf(kind), page, names.toList(), tools.toList(), gcodes.toList(), answersOf(answerIds, answers))
        }.toParcel()

        override fun bedShape(): BedShapeParcel = runBlocking { engine.bedShape() }.toParcel()

        override fun loadBedShape(path: String): BedShapeParcel = runBlocking { engine.loadBedShape(ModelPath(path)) }.toParcel()

        override fun bedPreviewGrid(points: DoubleArray): DoubleArray =
            runBlocking { engine.bedPreview((0 until points.size / 2).map { Point2(points[2 * it], points[2 * it + 1]) }) }.numbers()

        override fun setBedShape(
            kind: String,
            sizeX: Double,
            sizeY: Double,
            originX: Double,
            originY: Double,
            diameter: Double,
            customPoints: DoubleArray,
            texture: String,
            model: String,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetSettingsParcel = runBlocking {
            engine.setBedShape(
                shape = BedShape(
                    kind = BedShapeKind.valueOf(kind),
                    sizeX = sizeX,
                    sizeY = sizeY,
                    originX = originX,
                    originY = originY,
                    diameter = diameter,
                    texture = texture,
                    model = model,
                    points = (0 until customPoints.size / 2).map { Point2(customPoints[2 * it], customPoints[2 * it + 1]) },
                ),
                answers = answersOf(answerIds, answers),
            )
        }.toParcel()

        override fun compatiblePresetChoices(kind: String, key: String): PresetNamesParcel =
            runBlocking { engine.compatiblePresetChoices(PresetKind.valueOf(kind), key) }.toParcel()

        override fun setSettingsMode(
            kind: String,
            mode: String,
            models: Array<ModelSettingsParcel>?,
            plate: ModelSettingsParcel?,
            parent: ModelSettingsParcel?,
        ): PresetSettingsParcel = runBlocking {
            engine.setSettingsMode(PresetKind.valueOf(kind), SettingsMode.valueOf(mode), modelRequestOf(models, plate, parent))
        }.toParcel()

        override fun setSettingsVariant(
            kind: String,
            page: String,
            variant: Int,
            answerIds: Array<String>,
            answers: BooleanArray,
            models: Array<ModelSettingsParcel>?,
            plate: ModelSettingsParcel?,
            parent: ModelSettingsParcel?,
        ): PresetSettingsParcel = runBlocking {
            engine.setSettingsVariant(
                PresetKind.valueOf(kind),
                page,
                variant,
                answersOf(answerIds, answers),
                modelRequestOf(models, plate, parent),
            )
        }.toParcel()

        override fun extruderSync(kind: String, page: String): ExtruderSyncParcel =
            runBlocking { engine.extruderSync(PresetKind.valueOf(kind), page) }.toParcel()

        override fun syncExtruders(
            kind: String,
            page: String,
            keys: Array<String>,
            indexes: IntArray,
            answerIds: Array<String>,
            answers: BooleanArray,
        ): PresetSettingsParcel = runBlocking {
            engine.syncExtruders(PresetKind.valueOf(kind), page, keys.zip(indexes.toList(), ::ExtruderCopy), answersOf(answerIds, answers))
        }.toParcel()

        override fun settingTooltip(kind: String, id: String): Array<OrcaTextParcel> =
            runBlocking { engine.settingTooltip(PresetKind.valueOf(kind), id) }.toParcels()

        override fun checkPresetName(kind: String, name: String): PresetNameParcel =
            runBlocking { engine.checkPresetName(PresetKind.valueOf(kind), name) }.toParcel()

        override fun filamentTemperatureWarning(): Array<String> = runBlocking {
            engine.filamentTemperatureWarning()?.let { arrayOf(it.preset, it.text) } ?: emptyArray()
        }

        override fun suppressFilamentTemperatureWarning(preset: String) = runBlocking { engine.suppressFilamentTemperatureWarning(preset) }

        override fun savePreset(kind: String, name: String, detach: Boolean, saveToProject: Boolean, unticked: Array<String>): PresetSettingsParcel =
            runBlocking { engine.savePreset(PresetKind.valueOf(kind), name, detach, saveToProject, unticked.toList()) }.toParcel()

        override fun deletePreset(kind: String, answerIds: Array<String>, answers: BooleanArray): PresetSettingsParcel =
            runBlocking { engine.deletePreset(PresetKind.valueOf(kind), answersOf(answerIds, answers)) }.toParcel()

        override fun appConfigValues(keys: Array<String>, section: String): AppConfigParcel =
            runBlocking { engine.appConfigValues(keys.toList(), section) }.toParcel()

        override fun setAppConfigValue(key: String, value: String, section: String): AppConfigParcel =
            runBlocking { engine.setAppConfigValue(key, value, section) }.toParcel()

        override fun recentProjects(): AppConfigParcel = runBlocking { engine.recentProjects() }.toRecentProjectsParcel()

        override fun setRecentProjects(projects: Array<String>): AppConfigParcel =
            runBlocking { engine.setRecentProjects(projects.toList()) }.toRecentProjectsParcel()

        override fun slice(request: SliceRequestParcel, callback: ISliceCallback) {
            startJob(request.toSliceRequest(), callback)
        }

        override fun cancel(jobId: String): Boolean = runBlocking { engine.cancel(SliceJobId(jobId)) }

        override fun selectPlate(index: Int, count: Int) = runBlocking { engine.selectPlate(index, count) }

        override fun setLanguage(catalog: String) = runBlocking { engine.setLanguage(catalog) }

        override fun validatePlate(plate: Array<PlacedModelParcel>, profiles: ProfilesParcel, plateSettings: ModelSettingsParcel): PlateValidationParcel? =
            runBlocking { engine.validatePlate(plate.toPlacedModels(), profiles.toProfiles(), plateSettings.toModelSettings()) }?.toParcel()

        override fun imexPreSliceWarnings(
            plate: Array<PlacedModelParcel>,
            profiles: ProfilesParcel,
            plateSettings: Array<ModelSettingsParcel>,
            plates: IntArray,
        ): ImexWarningsParcel = runBlocking {
            engine.imexPreSliceWarnings(plate.toPlacedModels(), profiles.toProfiles(), plateSettings.map { it.toModelSettings() }, plates.toList())
        }.toImexWarningsParcel()

        override fun overhangNormalZ(profiles: ProfilesParcel): Double =
            runBlocking { engine.overhangNormalZ(profiles.toProfiles()) }?.toDouble() ?: Double.NaN

        override fun objectMasses(plate: Array<PlacedModelParcel>, profiles: ProfilesParcel): ObjectMassesParcel? =
            runBlocking { engine.objectMasses(plate.toPlacedModels(), profiles.toProfiles()) }?.toObjectMassesParcel()

        override fun thumbnailSizes(profiles: ProfilesParcel): ThumbnailSizesParcel =
            runBlocking { engine.thumbnailSizes(profiles.toProfiles()) }.toParcel()
    }

    private fun startJob(request: SliceRequest, callback: ISliceCallback) {
        val accepted = synchronized(jobLock) {
            if (activeJobId != null) {
                false
            } else {
                activeJobId = request.jobId
                enterForeground(request)
                true
            }
        }
        if (!accepted) {
            callback.deliver {
                onFinished(
                    SliceOutcome.Failure(
                        jobId = request.jobId,
                        code = SliceFailureCode.ENGINE_BUSY,
                        message = "Another slicing job is running",
                        recoverable = true,
                    ).toParcel(),
                )
            }
            return
        }

        scope.launch {
            val outcome = try {
                engine.slice(request) { progress ->
                    notifications.update(request, progress)
                    callback.deliver {
                        onProgress(progress.jobId.value, progress.fraction, progress.stage.name, progress.detail)
                    }
                }
            } catch (_: CancellationException) {
                // The service is being destroyed; the engine has already stopped the job.
                SliceOutcome.Cancelled(request.jobId)
            } catch (error: Exception) {
                Log.e(TAG, "Slicing job failed", error)
                SliceOutcome.Failure(
                    jobId = request.jobId,
                    code = SliceFailureCode.SLICING_FAILED,
                    message = error.message ?: error.javaClass.name,
                    recoverable = false,
                )
            }
            synchronized(jobLock) {
                activeJobId = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                notifications.stopped()
                stopSelf()
            }
            callback.deliver { onFinished(outcome.toParcel()) }
        }
    }

    /** The binding app is visible when the user starts a job, so the start is allowed. */
    private fun enterForeground(request: SliceRequest) {
        try {
            startForegroundService(Intent(this, javaClass))
            val notification = notifications.started(request)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(SliceNotifications.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(SliceNotifications.NOTIFICATION_ID, notification)
            }
        } catch (error: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException: the job still runs while
            // the app stays visible.
            Log.w(TAG, "Slicing without a foreground service", error)
        }
    }

    /** A client that died keeps no claim on the job, which finishes regardless. */
    private inline fun ISliceCallback.deliver(call: ISliceCallback.() -> Unit) {
        try {
            call()
        } catch (error: RemoteException) {
            Log.w(TAG, "Slicing client is gone", error)
        }
    }

    internal companion object {
        const val ACTION_CANCEL = "app.orcinus.shadow.slicing.service.action.CANCEL"
        const val EXTRA_JOB_ID = "app.orcinus.shadow.slicing.service.extra.JOB_ID"
        private const val TAG = "SlicerService"
    }
}
