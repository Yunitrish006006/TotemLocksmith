(.dependencies | type) == "array"
and (.dependencies | length) == 2
and ([
  .dependencies[]
  | select(
      type == "object"
      and .project_id == $fabric
      and .version_id == null
      and .file_name == null
      and .dependency_type == "required"
    )
] | length) == 1
and ([
  .dependencies[]
  | select(
      type == "object"
      and .project_id == $core
      and .version_id == $core_id
      and .file_name == null
      and .dependency_type == "required"
    )
] | length) == 1
