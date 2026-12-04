-- ObraStock · Migración de permisos por rol (30/11/2026)
-- Pegar en Neon → SQL Editor → Run. Se puede ejecutar más de una vez.
--   · Maestro de obra: ahora registra compras además de consumos.
--   · Bodeguero: puede agregar materiales nuevos al catálogo y a la bodega de sus obras.

-- Materiales: todos leen el catálogo; administrador y bodeguero agregan materiales nuevos (POST);
-- solo el administrador cambia precios y datos del catálogo (PUT)
drop policy if exists mat_leer on public."Materiales";
create policy mat_leer on public."Materiales" for select to authenticated using (true);
drop policy if exists mat_crear on public."Materiales";
create policy mat_crear on public."Materiales" for insert to authenticated
  with check (public.rol_actual() in ('ADMINISTRADOR', 'BODEGUERO'));
drop policy if exists mat_editar on public."Materiales";
create policy mat_editar on public."Materiales" for update to authenticated
  using (public.es_admin()) with check (public.es_admin());

-- Existencias: las ven los asignados a la obra; el administrador las configura en cualquier obra
-- y el bodeguero puede agregar un material (con su mínimo) a la bodega de SUS obras
drop policy if exists exi_leer on public."Existencias";
create policy exi_leer on public."Existencias" for select to authenticated
  using (public.es_admin() or public.es_miembro("OBR_Codigo"));
drop policy if exists exi_crear on public."Existencias";
create policy exi_crear on public."Existencias" for insert to authenticated
  with check (public.es_admin() or (public.rol_actual() = 'BODEGUERO' and public.es_miembro("OBR_Codigo")));
drop policy if exists exi_editar on public."Existencias";
create policy exi_editar on public."Existencias" for update to authenticated
  using (public.es_admin() or (public.rol_actual() = 'BODEGUERO' and public.es_miembro("OBR_Codigo")))
  with check (public.es_admin() or (public.rol_actual() = 'BODEGUERO' and public.es_miembro("OBR_Codigo")));
drop policy if exists exi_borrar on public."Existencias";
create policy exi_borrar on public."Existencias" for delete to authenticated using (public.es_admin());

-- Movimientos:
--   · los ven los asignados a la obra y el administrador
--   · todos los roles registran compras y consumos en las obras donde están asignados
--   · nadie registra a nombre de otro; solo el administrador elimina
drop policy if exists mov_leer on public."Movimientos";
create policy mov_leer on public."Movimientos" for select to authenticated
  using (public.es_admin() or public.es_miembro("OBR_Codigo"));
drop policy if exists mov_crear on public."Movimientos";
create policy mov_crear on public."Movimientos" for insert to authenticated
  with check (
    "USU_Codigo" = public.usuario_actual()
    and (public.es_admin() or public.es_miembro("OBR_Codigo"))
  );

notify pgrst, 'reload schema';
