# Moshi Kotlin adapters and Gson caches rely on constructor/property metadata.
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault
-keep class team.bjtuss.bjtuselfservice.jsonclass.** { *; }

# Update responses are parsed reflectively outside the DTO package.
-keep class team.bjtuss.bjtuselfservice.repository.GitHubRelease { *; }
-keep class team.bjtuss.bjtuselfservice.repository.Asset { *; }

# Preserve the Gson format used by saved grade selections.
-keep class team.bjtuss.bjtuselfservice.entity.GradeSelectionRecord { *; }

# Java classroom DTOs are loaded by the HTML/JSON bridge and accessed by name.
-keep class team.bjtuss.bjtuselfservice.web.ClassroomCapacityService$ClassroomCapacity { *; }
-keep class team.bjtuss.bjtuselfservice.web.ClassroomCapacityService$BuildingInfo { *; }
